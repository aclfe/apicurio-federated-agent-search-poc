package io.apicurio.registry.federation.poc.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import io.apicurio.registry.federation.poc.a2a.AgentCapabilities;
import io.apicurio.registry.federation.poc.a2a.AgentInterface;
import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResults;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * An in-process stand-in for a peer Apicurio Registry instance, serving the real A2A endpoints the
 * coordinator talks to:
 *
 * <ul>
 *   <li>{@code GET /.well-known/agent.json} - the peer's Agent Card, optionally advertising the
 *       agent-search extension (so the coordinator can discover structured-search capability);</li>
 *   <li>{@code GET /.well-known/agents/public} - the peer's public agents only, unfiltered;</li>
 *   <li>{@code POST /.well-known/agents/search} - server-side structured search over all
 *       visibilities (public + entitled + private), representing an entitlement-aware peer that
 *       trusts the forwarded token.</li>
 * </ul>
 *
 * Serialization uses the same mirrored A2A beans the coordinator deserializes with, so the wire
 * contract is exercised end to end. Latency and status overrides let tests reproduce slow and
 * failing peers deterministically.
 */
public class MockPeerServer {

    public enum Visibility { PUBLIC, ENTITLED, PRIVATE }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final boolean advertiseStructuredSearch;
    private final int latencyMs;
    private final int status;
    private final List<MockAgent> agents;
    private final AtomicInteger requestCount = new AtomicInteger();

    private HttpServer server;
    private int port;

    private MockPeerServer(Builder b) {
        this.advertiseStructuredSearch = b.advertiseStructuredSearch;
        this.latencyMs = b.latencyMs;
        this.status = b.status;
        this.agents = b.agents;
    }

    public static Builder builder() {
        return new Builder();
    }

    public MockPeerServer start() {
        return start(0);
    }

    public MockPeerServer start(int boundPort) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", boundPort), 0);
            server.createContext("/.well-known/agent.json", wrap(this::handleCard));
            server.createContext("/.well-known/agents/public", wrap(this::handlePublic));
            server.createContext("/.well-known/agents/search", wrap(this::handleSearch));
            server.start();
            port = server.getAddress().getPort();
            return this;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start mock peer", e);
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    public String url() {
        return "http://127.0.0.1:" + port;
    }

    public int requestCount() {
        return requestCount.get();
    }

    /** A URL that nothing is listening on, so a connection attempt is refused (models a down peer). */
    public static String reserveClosedUrl() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return "http://127.0.0.1:" + socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reserve a closed port", e);
        }
    }

    private HttpHandler wrap(HttpHandler delegate) {
        return exchange -> {
            requestCount.incrementAndGet();
            if (latencyMs > 0) {
                try {
                    Thread.sleep(latencyMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (status != 200) {
                exchange.sendResponseHeaders(status, -1);
                exchange.close();
                return;
            }
            delegate.handle(exchange);
        };
    }

    private void handleCard(HttpExchange exchange) throws IOException {
        ObjectNode card = MAPPER.createObjectNode();
        card.put("name", "Mock Peer Registry");
        card.put("protocolVersion", "1.0");
        ObjectNode capabilities = card.putObject("capabilities");
        capabilities.put("streaming", false);
        if (advertiseStructuredSearch) {
            ArrayNode extensions = capabilities.putArray("extensions");
            ObjectNode ext = extensions.addObject();
            ext.put("uri", "https://apicur.io/a2a/ext/agent-search");
            ext.putObject("params").put("structuredFilters", true);
        }
        writeJson(exchange, MAPPER.writeValueAsString(card));
    }

    private void handlePublic(HttpExchange exchange) throws IOException {
        List<AgentSearchResult> results = new ArrayList<>();
        for (MockAgent agent : agents) {
            if (agent.visibility == Visibility.PUBLIC) {
                results.add(toResult(agent));
            }
        }
        writeJson(exchange, MAPPER.writeValueAsString(new AgentSearchResults(results.size(), results)));
    }

    private void handleSearch(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        AgentSearchRequest request = body.length == 0
                ? new AgentSearchRequest() : MAPPER.readValue(body, AgentSearchRequest.class);

        List<AgentSearchResult> results = new ArrayList<>();
        for (MockAgent agent : agents) {
            if (matchesServerSide(agent, request)) {
                results.add(toResult(agent));
            }
        }
        writeJson(exchange, MAPPER.writeValueAsString(new AgentSearchResults(results.size(), results)));
    }

    private boolean matchesServerSide(MockAgent agent, AgentSearchRequest request) {
        String query = request.getQuery();
        if (query != null && !query.isBlank()) {
            String needle = query.trim().replace("*", "").toLowerCase(Locale.ROOT);
            boolean hit = contains(agent.name, needle) || contains(agent.artifactId, needle)
                    || contains(agent.description, needle);
            if (!hit) {
                return false;
            }
        }
        if (request.getFilters() != null && request.getFilters().getSkills() != null) {
            for (String skill : request.getFilters().getSkills()) {
                if (!agent.skills.contains(skill)) {
                    return false;
                }
            }
        }
        if (request.getFilters() != null && request.getFilters().getCapabilities() != null
                && Boolean.TRUE.equals(request.getFilters().getCapabilities().get("streaming"))
                && !agent.streaming) {
            return false;
        }
        return true;
    }

    private AgentSearchResult toResult(MockAgent agent) {
        return AgentSearchResult.builder()
                .groupId(agent.groupId)
                .artifactId(agent.artifactId)
                .name(agent.name)
                .description(agent.description)
                .owner(agent.owner)
                .version("1")
                .createdOn(agent.createdOn)
                .skills(agent.skills)
                .supportedInterfaces(List.of(new AgentInterface(agent.interfaceUrl, "http+json", "1.0")))
                .capabilities(new AgentCapabilities(agent.streaming, false))
                .build();
    }

    private boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }

    private void writeJson(HttpExchange exchange, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static final class MockAgent {
        final String name;
        final String groupId;
        final String artifactId;
        final String description;
        final String owner;
        final Visibility visibility;
        final List<String> skills;
        final boolean streaming;
        final String interfaceUrl;
        final long createdOn;

        MockAgent(String name, String groupId, String artifactId, String description, String owner,
                Visibility visibility, List<String> skills, boolean streaming, String interfaceUrl,
                long createdOn) {
            this.name = name;
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.description = description;
            this.owner = owner;
            this.visibility = visibility;
            this.skills = skills;
            this.streaming = streaming;
            this.interfaceUrl = interfaceUrl;
            this.createdOn = createdOn;
        }
    }

    public static final class Builder {
        private boolean advertiseStructuredSearch = false;
        private int latencyMs = 0;
        private int status = 200;
        private final List<MockAgent> agents = new ArrayList<>();

        public Builder structuredSearch(boolean advertise) {
            this.advertiseStructuredSearch = advertise;
            return this;
        }

        public Builder latencyMs(int latencyMs) {
            this.latencyMs = latencyMs;
            return this;
        }

        public Builder status(int status) {
            this.status = status;
            return this;
        }

        public Builder agent(String name, String artifactId, Visibility visibility, List<String> skills,
                boolean streaming) {
            String iface = "https://agents.example/" + artifactId;
            agents.add(new MockAgent(name, "agents", artifactId, name + " description", "peer-owner",
                    visibility, skills, streaming, iface, System.currentTimeMillis()));
            return this;
        }

        public Builder agent(String name, String artifactId, Visibility visibility, List<String> skills,
                boolean streaming, String interfaceUrl, String owner, long createdOn) {
            agents.add(new MockAgent(name, "agents", artifactId, name + " description", owner,
                    visibility, skills, streaming, interfaceUrl, createdOn));
            return this;
        }

        public MockPeerServer build() {
            return new MockPeerServer(this);
        }
    }
}
