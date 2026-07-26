package io.apicurio.registry.federation.poc.config;

import io.apicurio.registry.federation.poc.entitlement.FederationTrustModel;
import io.apicurio.registry.federation.poc.fanout.DedupStrategy;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Locale;

/**
 * Configuration for the federated agent search coordinator.
 *
 * <p>In the real registry these would carry {@code @Info} annotations and live in the {@code app}
 * module so the config-doc generator picks them up; here they are plain MicroProfile properties so
 * the POC stays self-contained. Names follow the project's {@code apicurio.<category>.<feature>.<aspect>}
 * convention.
 */
@ApplicationScoped
public class FederationConfig {

    @ConfigProperty(name = "apicurio.federation.enabled", defaultValue = "true")
    boolean enabled;

    /**
     * Global fan-out deadline. Once this elapses the coordinator returns whatever peers have
     * answered; the rest are reported as {@code TIMEOUT}. This bounds the caller's worst case
     * regardless of how many peers are configured or how slow the slowest one is.
     */
    @ConfigProperty(name = "apicurio.federation.search.deadline.seconds", defaultValue = "5")
    int searchDeadlineSeconds;

    /**
     * Per-peer transport timeout applied to each individual peer request. Always smaller than the
     * global deadline so a single slow peer cannot consume the whole budget.
     */
    @ConfigProperty(name = "apicurio.federation.peer.timeout.seconds", defaultValue = "3")
    int peerTimeoutSeconds;

    @ConfigProperty(name = "apicurio.federation.peer.max-results", defaultValue = "100")
    int peerMaxResults;

    /**
     * Trust model governing which peer surface is queried. {@code public-only} (default) queries
     * only each peer's public agent surface, because a peer cannot evaluate the calling user's
     * local entitlements. See entitlement/FederationVisibilityPolicy.
     */
    @ConfigProperty(name = "apicurio.federation.trust.model", defaultValue = "public-only")
    String trustModel;

    /**
     * How duplicate agents (the same logical agent seen on more than one source) are collapsed.
     */
    @ConfigProperty(name = "apicurio.federation.dedup.strategy", defaultValue = "local-first")
    String dedupStrategy;

    @ConfigProperty(name = "apicurio.federation.circuit-breaker.failure-threshold", defaultValue = "3")
    int circuitBreakerFailureThreshold;

    @ConfigProperty(name = "apicurio.federation.circuit-breaker.open.seconds", defaultValue = "30")
    int circuitBreakerOpenSeconds;

    @ConfigProperty(name = "apicurio.federation.url.allowed-schemes", defaultValue = "https")
    List<String> allowedSchemes;

    public boolean enabled() {
        return enabled;
    }

    public int searchDeadlineSeconds() {
        return searchDeadlineSeconds;
    }

    public int peerTimeoutSeconds() {
        return peerTimeoutSeconds;
    }

    public int peerMaxResults() {
        return peerMaxResults;
    }

    public FederationTrustModel trustModel() {
        return FederationTrustModel.fromConfig(trustModel);
    }

    public DedupStrategy dedupStrategy() {
        return DedupStrategy.fromConfig(dedupStrategy);
    }

    public int circuitBreakerFailureThreshold() {
        return circuitBreakerFailureThreshold;
    }

    public int circuitBreakerOpenSeconds() {
        return circuitBreakerOpenSeconds;
    }

    public List<String> allowedSchemes() {
        return allowedSchemes.stream().map(s -> s.toLowerCase(Locale.ROOT)).toList();
    }
}
