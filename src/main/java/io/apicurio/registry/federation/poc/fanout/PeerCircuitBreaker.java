package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.config.FederationConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A circuit breaker keyed by peer id, so one failing peer is isolated without affecting the others.
 *
 * <p>Design fork #2 asked for per-peer isolation. MicroProfile's {@code @CircuitBreaker} is scoped
 * to a <em>method</em>, not a method argument, so it cannot trip per peer. A production
 * implementation should build one guarded breaker per peer via SmallRye Fault Tolerance's
 * programmatic {@code FaultTolerance}/{@code Guard} API rather than hand-rolling; this POC uses a
 * minimal keyed breaker to demonstrate the semantics the design requires (open after N consecutive
 * failures, half-open trial after a cool-down).
 */
@ApplicationScoped
public class PeerCircuitBreaker {

    @Inject
    FederationConfig config;

    private final Map<String, Integer> consecutiveFailures = new ConcurrentHashMap<>();
    private final Map<String, Long> openUntil = new ConcurrentHashMap<>();

    /**
     * @return true if the breaker for this peer is open and the cool-down has not elapsed. When the
     *         cool-down has elapsed the breaker moves to half-open (this call returns false to allow
     *         a single trial).
     */
    public synchronized boolean isOpen(String peerId) {
        Long until = openUntil.get(peerId);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() < until) {
            return true;
        }
        // Cool-down elapsed: half-open. Clear the open marker so one trial request is allowed.
        openUntil.remove(peerId);
        return false;
    }

    public synchronized void recordSuccess(String peerId) {
        consecutiveFailures.remove(peerId);
        openUntil.remove(peerId);
    }

    public synchronized void recordFailure(String peerId) {
        int failures = consecutiveFailures.merge(peerId, 1, Integer::sum);
        if (failures >= config.circuitBreakerFailureThreshold()) {
            openUntil.put(peerId, System.currentTimeMillis() + config.circuitBreakerOpenSeconds() * 1000L);
        }
    }

    /** Test/inspection helper: current consecutive-failure count for a peer. */
    public int failureCount(String peerId) {
        return consecutiveFailures.getOrDefault(peerId, 0);
    }
}
