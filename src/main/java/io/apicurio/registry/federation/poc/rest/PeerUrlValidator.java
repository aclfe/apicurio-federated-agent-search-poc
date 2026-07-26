package io.apicurio.registry.federation.poc.rest;

import io.apicurio.registry.federation.poc.config.FederationConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

/**
 * Validates a peer URL at registration time (#8574). Rejects unparseable URLs, disallowed schemes,
 * hostless URLs, and, notably, URLs that embed credentials in the userinfo component. The last check
 * enforces the credential-by-reference rule: secrets belong in {@code credentialSecretRef}, never in
 * the stored URL (which is replicated through every storage backend).
 */
@ApplicationScoped
public class PeerUrlValidator {

    @Inject
    FederationConfig config;

    public void validate(String url) {
        validate(url, config.allowedSchemes());
    }

    /**
     * Pure validation against an explicit scheme allowlist, so the rules can be unit-tested without
     * booting the application.
     */
    public static void validate(String url, List<String> allowedSchemes) {
        if (url == null || url.isBlank()) {
            throw new PeerUrlValidationException("Peer URL must not be empty");
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new PeerUrlValidationException("Peer URL is not a valid URI");
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            throw new PeerUrlValidationException("Peer URL must be absolute (include a scheme)");
        }
        if (!allowedSchemes.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new PeerUrlValidationException(
                    "Peer URL scheme '" + scheme + "' is not allowed; allowed schemes: " + allowedSchemes);
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new PeerUrlValidationException("Peer URL must include a host");
        }
        if (uri.getUserInfo() != null) {
            throw new PeerUrlValidationException(
                    "Peer URL must not embed credentials; use credentialSecretRef instead");
        }
    }
}
