package io.apicurio.registry.federation.poc.e2e;

import io.apicurio.registry.federation.poc.demo.MockPeerServer;
import io.apicurio.registry.federation.poc.demo.MockPeerServer.Visibility;
import io.apicurio.registry.federation.poc.fanout.CapabilityNegotiator;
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
 * Under the token-passthrough trust model, a structured-capable peer answers server-side (and may
 * expose entitled/private agents when the forwarded token authorizes it), while a public-only peer
 * still degrades to public + local filtering. This is the payoff of capability negotiation
 * (design fork #1) combined with the trust model (design fork #3).
 */
@QuarkusTest
@TestProfile(TokenPassthroughTestProfile.class)
class FederatedSearchTokenPassthroughTest {

    @Inject
    LocalAgentSource localSource;

    @Inject
    PeerRegistryStore peerStore;

    @Inject
    CapabilityNegotiator negotiator;

    private final List<MockPeerServer> servers = new ArrayList<>();

    @BeforeEach
    void reset() {
        peerStore.list().forEach(p -> peerStore.delete(p.getId()));
        localSource.clear();
        negotiator.invalidateAll();
    }

    @AfterEach
    void tearDown() {
        servers.forEach(MockPeerServer::stop);
        servers.clear();
    }

    @Test
    void structuredCapablePeer_answersServerSide_andPrivateCrossesWithToken() {
        MockPeerServer peer = start(MockPeerServer.builder()
                .structuredSearch(true)
                .agent("Public Translator", "pub", Visibility.PUBLIC, List.of("translate"), false)
                .agent("Private Translator", "priv", Visibility.PRIVATE, List.of("translate"), false));
        registerPeer("es-peer", peer.url());

        JsonPath body = federatedSearch("{\"filters\":{\"skills\":[\"translate\"]}}", "caller-token");

        assertEquals("OK", outcomeOf(body, "es-peer"));
        List<String> names = body.getList("agents.name");
        assertTrue(names.contains("Public Translator"));
        assertTrue(names.contains("Private Translator"),
                "with token passthrough a capable peer may return private agents");
        assertEquals(2L, body.getLong("count"));
    }

    @Test
    void publicOnlyPeer_degradesAndPrivateStaysHidden() {
        MockPeerServer peer = start(MockPeerServer.builder()
                .structuredSearch(false)
                .agent("Public Only", "pub", Visibility.PUBLIC, List.of("translate"), false)
                .agent("Private Only", "priv", Visibility.PRIVATE, List.of("translate"), false));
        registerPeer("sql-peer", peer.url());

        JsonPath body = federatedSearch("{\"filters\":{\"skills\":[\"translate\"]}}", "caller-token");

        assertEquals("DEGRADED", outcomeOf(body, "sql-peer"));
        List<String> names = body.getList("agents.name");
        assertTrue(names.contains("Public Only"));
        assertFalse(names.contains("Private Only"),
                "a public-only peer exposes only public agents even under token passthrough");
        assertEquals(1L, body.getLong("count"));
    }

    private MockPeerServer start(MockPeerServer.Builder builder) {
        MockPeerServer server = builder.build().start();
        servers.add(server);
        return server;
    }

    private void registerPeer(String name, String url) {
        given().contentType(ContentType.JSON)
                .body(Map.of("name", name, "url", url, "priority", 1))
                .when().post("/apis/registry/v3/admin/peers")
                .then().statusCode(201);
    }

    private JsonPath federatedSearch(String body, String token) {
        return given().contentType(ContentType.JSON).body(body)
                .header("Authorization", "Bearer " + token)
                .when().post("/apis/registry/v3/search/federated?includeLocal=false")
                .then().statusCode(200).extract().jsonPath();
    }

    private String outcomeOf(JsonPath body, String sourceName) {
        List<Map<String, Object>> peers = body.getList("peers");
        return peers.stream()
                .filter(p -> sourceName.equals(p.get("name")))
                .map(p -> (String) p.get("outcome"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No source named " + sourceName));
    }
}
