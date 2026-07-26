package io.apicurio.registry.federation.poc.e2e;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/**
 * Token-passthrough trust model, used to exercise server-side structured search against a capable
 * peer and graceful degradation against a public-only peer.
 */
public class TokenPassthroughTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "apicurio.federation.trust.model", "token-passthrough",
                "apicurio.federation.peer.timeout.seconds", "2",
                "apicurio.federation.search.deadline.seconds", "3",
                "apicurio.federation.url.allowed-schemes", "http,https");
    }
}
