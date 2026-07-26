package io.apicurio.registry.federation.poc.e2e;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/**
 * Default trust model (public-only), with the fan-out timeouts shortened so the partial-results test
 * runs quickly and deterministically.
 */
public class PublicOnlyTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "apicurio.federation.trust.model", "public-only",
                "apicurio.federation.peer.timeout.seconds", "2",
                "apicurio.federation.search.deadline.seconds", "3",
                "apicurio.federation.circuit-breaker.failure-threshold", "3",
                "apicurio.federation.url.allowed-schemes", "http,https");
    }
}
