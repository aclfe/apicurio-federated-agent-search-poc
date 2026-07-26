package io.apicurio.registry.federation.poc.fanout;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResults;
import io.apicurio.registry.federation.poc.config.FederationConfig;
import io.apicurio.registry.federation.poc.fanout.PeerQueryPlan.Surface;
import io.apicurio.registry.federation.poc.peer.PeerRegistry;
import io.vertx.core.buffer.Buffer;
import io.vertx.ext.web.client.HttpRequest;
import io.vertx.ext.web.client.HttpResponse;
import io.vertx.ext.web.client.WebClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;

/**
 * Issues a single non-blocking search against one peer and maps every possible ending, success,
 * timeout, connection failure, bad status, into a {@link PeerQueryResult}. It never throws, so the
 * coordinator can compose all peer calls and always get partial results.
 *
 * <p>Built on the same Vert.x {@link WebClient} the registry's {@code HttpClientService} uses, but
 * non-blocking (no {@code .get()} on the calling thread) and with {@code followRedirects(false)} and
 * a per-peer transport timeout, which are the deltas design fork #2 called for.
 */
@ApplicationScoped
public class PeerSearchClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    WebClient webClient;

    @Inject
    FederationConfig config;

    @Inject
    LocalPostFilter localPostFilter;

    @Inject
    PeerCircuitBreaker circuitBreaker;

    public CompletableFuture<PeerQueryResult> searchAsync(PeerRegistry peer, AgentSearchRequest request,
            PeerQueryPlan plan, Optional<String> bearerToken) {

        long start = System.currentTimeMillis();
        String base = peer.getUrl().replaceAll("/+$", "");
        long timeoutMs = config.peerTimeoutSeconds() * 1000L;

        io.vertx.core.Future<HttpResponse<Buffer>> call;
        if (plan.surface() == Surface.SEARCH) {
            HttpRequest<Buffer> req = webClient.postAbs(base + "/.well-known/agents/search")
                    .timeout(timeoutMs).followRedirects(false)
                    .putHeader("Content-Type", "application/json");
            applyAuth(req, plan, bearerToken);
            call = req.sendBuffer(Buffer.buffer(writeJson(request)));
        } else {
            HttpRequest<Buffer> req = webClient
                    .getAbs(base + "/.well-known/agents/public")
                    .addQueryParam("limit", String.valueOf(config.peerMaxResults()))
                    .timeout(timeoutMs).followRedirects(false);
            applyAuth(req, plan, bearerToken);
            call = req.send();
        }

        return call.toCompletionStage().toCompletableFuture()
                .handle((response, error) -> toResult(peer, request, plan, response, error, start));
    }

    private void applyAuth(HttpRequest<Buffer> req, PeerQueryPlan plan, Optional<String> bearerToken) {
        if (plan.forwardToken() && bearerToken.isPresent()) {
            req.putHeader("Authorization", "Bearer " + bearerToken.get());
        }
    }

    private PeerQueryResult toResult(PeerRegistry peer, AgentSearchRequest request, PeerQueryPlan plan,
            HttpResponse<Buffer> response, Throwable error, long start) {
        long latency = System.currentTimeMillis() - start;

        if (error != null) {
            circuitBreaker.recordFailure(peer.getId());
            PeerSearchOutcome outcome = classify(error);
            return PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(), peer.getPriority(),
                    outcome, List.of(), latency, rootMessage(error));
        }

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            circuitBreaker.recordFailure(peer.getId());
            return PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(), peer.getPriority(),
                    PeerSearchOutcome.ERROR, List.of(), latency, "HTTP " + status);
        }

        try {
            AgentSearchResults parsed = MAPPER.readValue(response.bodyAsString(), AgentSearchResults.class);
            List<AgentSearchResult> agents = parsed.getAgents() == null ? List.of() : parsed.getAgents();

            boolean degraded = false;
            if (plan.postFilterLocally()) {
                agents = localPostFilter.apply(agents, request);
                // The peer could not narrow server-side, so the coordinator did it here. Applying
                // real criteria locally is the degradation, whether or not it dropped any rows.
                degraded = request != null && request.hasCriteria();
            }
            circuitBreaker.recordSuccess(peer.getId());
            PeerSearchOutcome outcome = degraded ? PeerSearchOutcome.DEGRADED : PeerSearchOutcome.OK;
            return PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(), peer.getPriority(),
                    outcome, agents, latency, null);
        } catch (Exception parseError) {
            circuitBreaker.recordFailure(peer.getId());
            return PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(), peer.getPriority(),
                    PeerSearchOutcome.ERROR, List.of(), latency, "Unparseable response body");
        }
    }

    private PeerSearchOutcome classify(Throwable error) {
        Throwable cause = rootCause(error);
        if (cause instanceof TimeoutException || cause.getClass().getSimpleName().contains("Timeout")) {
            return PeerSearchOutcome.TIMEOUT;
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException) {
            return PeerSearchOutcome.UNREACHABLE;
        }
        String msg = cause.getMessage() == null ? "" : cause.getMessage().toLowerCase(java.util.Locale.ROOT);
        if (msg.contains("timed out") || msg.contains("timeout")) {
            return PeerSearchOutcome.TIMEOUT;
        }
        if (msg.contains("connection refused") || msg.contains("connection reset")
                || msg.contains("failed to resolve") || msg.contains("no route")) {
            return PeerSearchOutcome.UNREACHABLE;
        }
        return PeerSearchOutcome.ERROR;
    }

    private Throwable rootCause(Throwable t) {
        Throwable current = t;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private String rootMessage(Throwable t) {
        Throwable cause = rootCause(t);
        return cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : ": " + cause.getMessage());
    }

    private String writeJson(AgentSearchRequest request) {
        try {
            return MAPPER.writeValueAsString(request);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize search request", e);
        }
    }
}
