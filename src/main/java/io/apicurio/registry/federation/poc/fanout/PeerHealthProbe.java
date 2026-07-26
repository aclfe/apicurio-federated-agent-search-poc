package io.apicurio.registry.federation.poc.fanout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.apicurio.registry.federation.poc.config.FederationConfig;
import io.apicurio.registry.federation.poc.peer.PeerRegistry;
import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import io.vertx.core.buffer.Buffer;
import io.vertx.ext.web.client.HttpResponse;
import io.vertx.ext.web.client.WebClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Discovers a peer's search capability the A2A-native way: by fetching the peer's own Agent Card
 * ({@code GET /.well-known/agent.json}) and reading the agent-search extension it advertises.
 *
 * <p>This mirrors the community A2A discovery direction referenced in the registry's own docs, where
 * an agent advertises a capability/interface rather than exposing a bespoke side-channel. The
 * registry already publishes itself as an agent via {@code RegistryAgentCardBuilder}, so a real
 * implementation would add the extension there.
 */
@ApplicationScoped
public class PeerHealthProbe {

    /** Extension URI a peer uses to advertise that it can service structured agent search. */
    public static final String AGENT_SEARCH_EXTENSION_URI = "https://apicur.io/a2a/ext/agent-search";

    private static final Logger log = Logger.getLogger(PeerHealthProbe.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    WebClient webClient;

    @Inject
    FederationConfig config;

    public PeerSearchCapability probe(PeerRegistry peer) {
        String cardUrl = peer.getUrl().replaceAll("/+$", "") + "/.well-known/agent.json";
        try {
            HttpResponse<Buffer> response = webClient.getAbs(cardUrl)
                    .timeout(config.peerTimeoutSeconds() * 1000L)
                    .followRedirects(false)
                    .send()
                    .toCompletionStage().toCompletableFuture().get();

            if (response.statusCode() != 200) {
                return PeerSearchCapability.UNKNOWN;
            }
            return parseCapability(response.bodyAsString());
        } catch (Exception e) {
            log.debugf("Agent Card probe failed for peer %s: %s", peer.getId(), e.getMessage());
            return PeerSearchCapability.UNKNOWN;
        }
    }

    PeerSearchCapability parseCapability(String cardJson) {
        try {
            JsonNode card = MAPPER.readTree(cardJson);
            JsonNode extensions = card.path("capabilities").path("extensions");
            if (extensions.isArray()) {
                for (JsonNode ext : extensions) {
                    if (AGENT_SEARCH_EXTENSION_URI.equals(ext.path("uri").asText(null))) {
                        boolean structured = ext.path("params").path("structuredFilters").asBoolean(false);
                        return structured ? PeerSearchCapability.STRUCTURED_SERVER_SIDE
                                : PeerSearchCapability.PUBLIC_ONLY;
                    }
                }
            }
            // Card reachable but no agent-search extension: it can still serve the public list.
            return PeerSearchCapability.PUBLIC_ONLY;
        } catch (Exception e) {
            return PeerSearchCapability.UNKNOWN;
        }
    }
}
