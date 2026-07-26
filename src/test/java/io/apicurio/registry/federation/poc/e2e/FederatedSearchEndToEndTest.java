package io.apicurio.registry.federation.poc.e2e;

import io.apicurio.registry.federation.poc.a2a.AgentInterface;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import io.apicurio.registry.federation.poc.demo.MockPeerServer;
import io.apicurio.registry.federation.poc.demo.MockPeerServer.Visibility;
import io.apicurio.registry.federation.poc.fanout.LocalAgentSource;
import io.apicurio.registry.federation.poc.peer.PeerRegistryStore;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The multi-instance integration test (#8579), realised with in-process mock peers standing in for
 * peer registry instances. Proves the behaviours the federated-search subtask calls out: parallel
 * fan-out bounded by a deadline, partial results with per-source status, de-duplication, capability
 * degradation, the public-only trust boundary, and per-peer circuit-breaking.
 */
@QuarkusTest
@TestProfile(PublicOnlyTestProfile.class)
class FederatedSearchEndToEndTest {

    @Inject
    LocalAgentSource localSource;

    @Inject
    PeerRegistryStore peerStore;

    private final List<MockPeerServer> servers = new ArrayList<>();

    @BeforeEach
    void reset() {
        peerStore.list().forEach(p -> peerStore.delete(p.getId()));
        localSource.clear();
    }

    @AfterEach
    void tearDown() {
        servers.forEach(MockPeerServer::stop);
        servers.clear();
    }

    @Test
    void partialResults_boundedByDeadline_reportPerSourceStatus() {
        localSource.register(localAgent("Home Translator", "https://agents.local/home", "local-owner",
                List.of("translate")));

        MockPeerServer healthy = start(MockPeerServer.builder()
                .agent("Alpha Translator", "alpha", Visibility.PUBLIC, List.of("translate"), false));
        MockPeerServer slow = start(MockPeerServer.builder()
                .latencyMs(5000)
                .agent("Slow Translator", "slow", Visibility.PUBLIC, List.of("translate"), false));
        String downUrl = MockPeerServer.reserveClosedUrl();

        registerPeer("healthy", healthy.url(), 1);
        registerPeer("slow", slow.url(), 2);
        registerPeer("down", downUrl, 3);

        long start = System.currentTimeMillis();
        JsonPath body = federatedSearch("{\"filters\":{\"skills\":[\"translate\"]}}", true, null);
        long elapsed = System.currentTimeMillis() - start;

        // Bounded: we did not wait for the 5s-slow peer.
        assertTrue(elapsed < 4500, "fan-out should return near the deadline, took " + elapsed + "ms");

        assertEquals("OK", outcomeOf(body, "local"));
        assertEquals("DEGRADED", outcomeOf(body, "healthy"));
        assertEquals("TIMEOUT", outcomeOf(body, "slow"));
        assertEquals("UNREACHABLE", outcomeOf(body, "down"));

        List<String> names = body.getList("agents.name");
        assertTrue(names.contains("Home Translator"));
        assertTrue(names.contains("Alpha Translator"));
        assertFalse(names.contains("Slow Translator"), "timed-out peer must not contribute");
        assertEquals(2L, body.getLong("count"));
    }

    @Test
    void duplicateAgent_localCopyWins() {
        localSource.register(localAgent("Shared Agent", "https://agents.shared/x", "local-owner",
                List.of("translate")));

        MockPeerServer peer = start(MockPeerServer.builder()
                .agent("Shared Agent", "shared", Visibility.PUBLIC, List.of("translate"), false,
                        "https://agents.shared/x", "peer-owner", 999));
        registerPeer("peer", peer.url(), 1);

        JsonPath body = federatedSearch("{\"filters\":{\"skills\":[\"translate\"]}}", true, null);

        assertEquals(1L, body.getLong("count"));
        assertEquals("local-owner", body.getList("agents.owner").get(0));
    }

    @Test
    void publicOnlyTrust_privateAgentNeverCrosses() {
        MockPeerServer peer = start(MockPeerServer.builder()
                .structuredSearch(true)
                .agent("Public Agent", "pub", Visibility.PUBLIC, List.of("x"), false)
                .agent("Secret Agent", "sec", Visibility.PRIVATE, List.of("x"), false));
        registerPeer("peer", peer.url(), 1);

        JsonPath body = federatedSearch("{}", false, null);

        List<String> names = body.getList("agents.name");
        assertTrue(names.contains("Public Agent"));
        assertFalse(names.contains("Secret Agent"), "private agents must not cross under public-only");
        assertEquals("OK", outcomeOf(body, "peer"));
    }

    @Test
    void capablePeer_stillDegradesUnderPublicOnly() {
        MockPeerServer peer = start(MockPeerServer.builder()
                .structuredSearch(true)
                .agent("Translator", "t", Visibility.PUBLIC, List.of("translate"), false)
                .agent("Summarizer", "s", Visibility.PUBLIC, List.of("summarize"), false));
        registerPeer("peer", peer.url(), 1);

        JsonPath body = federatedSearch("{\"filters\":{\"skills\":[\"translate\"]}}", false, null);

        assertEquals("DEGRADED", outcomeOf(body, "peer"));
        assertEquals(List.of("Translator"), body.getList("agents.name"));
        // Public-only never probes the card and never hits the server-side search surface:
        // exactly one request, to /.well-known/agents/public.
        assertEquals(1, peer.requestCount());
    }

    @Test
    void circuitBreaker_isolatesFailingPeer_afterThreshold() {
        MockPeerServer failing = start(MockPeerServer.builder().status(500)
                .agent("Never", "never", Visibility.PUBLIC, List.of("x"), false));
        MockPeerServer healthy = start(MockPeerServer.builder()
                .agent("Healthy", "healthy", Visibility.PUBLIC, List.of("x"), false));
        registerPeer("failing", failing.url(), 1);
        registerPeer("healthy", healthy.url(), 2);

        // Threshold is 3: calls 1-3 hit the failing peer and trip the breaker on the 3rd failure.
        for (int i = 0; i < 3; i++) {
            JsonPath body = federatedSearch("{}", false, null);
            assertEquals("ERROR", outcomeOf(body, "failing"));
        }
        int hitsBeforeOpen = failing.requestCount();

        JsonPath afterOpen = federatedSearch("{}", false, null);

        assertEquals("CIRCUIT_OPEN", outcomeOf(afterOpen, "failing"));
        assertEquals(hitsBeforeOpen, failing.requestCount(), "open breaker must not reach the peer");
        assertEquals("OK", outcomeOf(afterOpen, "healthy"));
        List<String> namesAfterOpen = afterOpen.getList("agents.name");
        assertTrue(namesAfterOpen.contains("Healthy"));
    }

    @Test
    void peerCrud_validatesAndPersists() {
        String id = given().contentType(ContentType.JSON)
                .body("{\"name\":\"eu\",\"url\":\"http://peer.example:8080\",\"credentialSecretRef\":\"eu-token\"}")
                .when().post("/apis/registry/v3/admin/peers")
                .then().statusCode(201)
                .body("credentialSecretRef", org.hamcrest.Matchers.equalTo("eu-token"))
                .extract().path("id");

        given().when().get("/apis/registry/v3/admin/peers/" + id).then().statusCode(200);

        given().contentType(ContentType.JSON)
                .body("{\"name\":\"bad\",\"url\":\"https://user:pw@peer.example\"}")
                .when().post("/apis/registry/v3/admin/peers")
                .then().statusCode(400)
                .body("code", org.hamcrest.Matchers.equalTo("INVALID_PEER_URL"));

        given().when().delete("/apis/registry/v3/admin/peers/" + id).then().statusCode(204);
        given().when().get("/apis/registry/v3/admin/peers/" + id).then().statusCode(404);
    }

    // --- helpers ---

    private MockPeerServer start(MockPeerServer.Builder builder) {
        MockPeerServer server = builder.build().start();
        servers.add(server);
        return server;
    }

    private void registerPeer(String name, String url, int priority) {
        given().contentType(ContentType.JSON)
                .body(Map.of("name", name, "url", url, "priority", priority))
                .when().post("/apis/registry/v3/admin/peers")
                .then().statusCode(201);
    }

    private JsonPath federatedSearch(String body, boolean includeLocal, String token) {
        var req = given().contentType(ContentType.JSON).body(body);
        if (token != null) {
            req = req.header("Authorization", "Bearer " + token);
        }
        return req.when()
                .post("/apis/registry/v3/search/federated?includeLocal=" + includeLocal)
                .then().statusCode(200).extract().jsonPath();
    }

    private String outcomeOf(JsonPath body, String sourceName) {
        List<Map<String, Object>> peers = body.getList("peers");
        return peers.stream()
                .filter(p -> sourceName.equals(p.get("name")))
                .map(p -> (String) p.get("outcome"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No source named " + sourceName + " in " + peers));
    }

    private AgentSearchResult localAgent(String name, String ifaceUrl, String owner, List<String> skills) {
        return AgentSearchResult.builder()
                .name(name)
                .groupId("local")
                .artifactId(name.toLowerCase().replace(' ', '-'))
                .description(name)
                .owner(owner)
                .version("1")
                .createdOn(System.currentTimeMillis())
                .skills(skills)
                .supportedInterfaces(List.of(new AgentInterface(ifaceUrl, "http+json", "1.0")))
                .build();
    }
}
