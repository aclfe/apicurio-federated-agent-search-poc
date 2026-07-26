package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import io.apicurio.registry.federation.poc.config.FederationConfig;
import io.apicurio.registry.federation.poc.entitlement.FederationTrustModel;
import io.apicurio.registry.federation.poc.entitlement.FederationVisibilityPolicy;
import io.apicurio.registry.federation.poc.peer.PeerRegistry;
import io.apicurio.registry.federation.poc.peer.PeerRegistryStore;
import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Coordinates a federated agent search (#8575): queries the local registry and every enabled peer in
 * parallel, bounded by a global deadline, then merges and de-duplicates the contributions. Peers
 * that fail, time out, or are circuit-broken are reported in the per-source status list rather than
 * failing the whole request, so the caller always gets an overall 200 with partial results.
 */
@ApplicationScoped
public class FederatedSearchService {

    private static final Logger log = Logger.getLogger(FederatedSearchService.class);

    @Inject
    FederationConfig config;

    @Inject
    PeerRegistryStore peerStore;

    @Inject
    LocalAgentSource localSource;

    @Inject
    PeerSearchClient peerClient;

    @Inject
    CapabilityNegotiator negotiator;

    @Inject
    FederationVisibilityPolicy visibilityPolicy;

    @Inject
    PeerCircuitBreaker circuitBreaker;

    @Inject
    ResultMerger merger;

    public FederatedSearchOutcome search(AgentSearchRequest request, boolean includeLocal,
            Optional<String> callerToken) {

        FederationTrustModel trust = config.trustModel();
        List<PeerCall> calls = new ArrayList<>();

        for (PeerRegistry peer : peerStore.listEnabled()) {
            calls.add(dispatch(peer, request, trust, callerToken));
        }

        // Bound the whole fan-out by the global deadline. Per-peer transport timeouts are smaller, so
        // a future should only still be pending here if the event loop itself was saturated.
        CompletableFuture<Void> all = CompletableFuture.allOf(
                calls.stream().map(c -> c.future).toArray(CompletableFuture[]::new));
        try {
            all.get(config.searchDeadlineSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            log.debugf("Federated search hit the %ds global deadline with pending peers",
                    config.searchDeadlineSeconds());
        } catch (Exception e) {
            log.debugf("Federated search fan-out interrupted: %s", e.getMessage());
        }

        List<PeerQueryResult> sources = new ArrayList<>();
        if (includeLocal) {
            sources.add(queryLocal(request));
        }
        for (PeerCall call : calls) {
            sources.add(collect(call));
        }

        List<AgentSearchResult> merged = merger.merge(sources, config.dedupStrategy());
        return new FederatedSearchOutcome(merged, sources);
    }

    private PeerCall dispatch(PeerRegistry peer, AgentSearchRequest request, FederationTrustModel trust,
            Optional<String> callerToken) {
        // The default (public-only) path never needs a capability probe: it always uses the public
        // surface. Only token-passthrough must probe to decide server-side vs local filtering.
        PeerSearchCapability capability = trust == FederationTrustModel.TOKEN_PASSTHROUGH
                ? negotiator.capabilityOf(peer) : PeerSearchCapability.PUBLIC_ONLY;
        PeerQueryPlan plan = visibilityPolicy.plan(trust, capability, request);
        Optional<String> token = trust == FederationTrustModel.TOKEN_PASSTHROUGH
                ? callerToken : Optional.empty();

        if (circuitBreaker.isOpen(peer.getId())) {
            PeerQueryResult skipped = PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(),
                    peer.getPriority(), PeerSearchOutcome.CIRCUIT_OPEN, List.of(), 0,
                    "Circuit open; peer skipped");
            return new PeerCall(peer, CompletableFuture.completedFuture(skipped));
        }
        return new PeerCall(peer, peerClient.searchAsync(peer, request, plan, token));
    }

    private PeerQueryResult collect(PeerCall call) {
        if (call.future.isDone() && !call.future.isCompletedExceptionally()) {
            return call.future.getNow(timeoutResult(call.peer));
        }
        call.future.cancel(true);
        return timeoutResult(call.peer);
    }

    private PeerQueryResult timeoutResult(PeerRegistry peer) {
        return PeerQueryResult.peer(peer.getId(), peer.getName(), peer.getUrl(), peer.getPriority(),
                PeerSearchOutcome.TIMEOUT, List.of(), config.searchDeadlineSeconds() * 1000L,
                "Exceeded global search deadline");
    }

    private PeerQueryResult queryLocal(AgentSearchRequest request) {
        long start = System.currentTimeMillis();
        List<AgentSearchResult> agents = localSource.search(request);
        return PeerQueryResult.local("local", PeerSearchOutcome.OK, agents,
                System.currentTimeMillis() - start);
    }

    private record PeerCall(PeerRegistry peer, CompletableFuture<PeerQueryResult> future) {
    }
}
