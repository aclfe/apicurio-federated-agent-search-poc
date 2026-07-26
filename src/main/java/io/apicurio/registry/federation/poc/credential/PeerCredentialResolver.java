package io.apicurio.registry.federation.poc.credential;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.ConfigProvider;

import java.util.Optional;

/**
 * Resolves a peer's {@code credentialSecretRef} into an actual bearer token at call time, so the
 * secret value is never persisted alongside the peer row.
 *
 * <p>This answers the credential-handling design fork raised on #8424: peer configuration is
 * replicated through each storage backend, so an inline credential column would leak the secret
 * into the KafkaSQL journal topic and the gitops backing git repository. Storing only a
 * <em>reference</em> keeps the secret out of those replication surfaces. In the operator
 * (#8578) the reference is a Kubernetes {@code secretRef}, matching the operator's existing
 * {@code *SecretRef} convention; in this POC the reference resolves against process config
 * ({@code apicurio.federation.secret.<ref>}), which stands in for the mounted secret.
 */
@ApplicationScoped
public class PeerCredentialResolver {

    /**
     * @param credentialSecretRef the reference stored on the peer row, or {@code null} for an
     *                            unauthenticated peer
     * @return the bearer token to present to the peer, if the reference resolves
     */
    public Optional<String> resolveBearerToken(String credentialSecretRef) {
        if (credentialSecretRef == null || credentialSecretRef.isBlank()) {
            return Optional.empty();
        }
        return ConfigProvider.getConfig()
                .getOptionalValue("apicurio.federation.secret." + credentialSecretRef, String.class);
    }
}
