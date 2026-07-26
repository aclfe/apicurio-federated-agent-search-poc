package io.apicurio.registry.federation.poc.rest;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Peer URL validation rules (#8574), including the credential-by-reference guard: a URL that embeds
 * userinfo is rejected so secrets never end up in the persisted, replicated URL.
 */
class PeerUrlValidatorTest {

    private static final List<String> HTTPS_ONLY = List.of("https");

    @Test
    void validHttpsUrl_accepted() {
        assertDoesNotThrow(() -> PeerUrlValidator.validate("https://registry.example.com", HTTPS_ONLY));
    }

    @Test
    void httpRejectedWhenOnlyHttpsAllowed() {
        PeerUrlValidationException e = assertThrows(PeerUrlValidationException.class,
                () -> PeerUrlValidator.validate("http://registry.example.com", HTTPS_ONLY));
        assertEquals("Peer URL scheme 'http' is not allowed; allowed schemes: [https]", e.getMessage());
    }

    @Test
    void httpAcceptedWhenAllowed() {
        assertDoesNotThrow(() ->
                PeerUrlValidator.validate("http://registry.example.com", List.of("http", "https")));
    }

    @Test
    void embeddedCredentials_rejected() {
        PeerUrlValidationException e = assertThrows(PeerUrlValidationException.class,
                () -> PeerUrlValidator.validate("https://user:secret@registry.example.com", HTTPS_ONLY));
        assertEquals("Peer URL must not embed credentials; use credentialSecretRef instead",
                e.getMessage());
    }

    @Test
    void relativeUrlWithoutScheme_rejected() {
        assertThrows(PeerUrlValidationException.class,
                () -> PeerUrlValidator.validate("registry.example.com/agents", HTTPS_ONLY));
    }

    @Test
    void malformedUri_rejected() {
        assertThrows(PeerUrlValidationException.class,
                () -> PeerUrlValidator.validate("https://exa mple.com", HTTPS_ONLY));
    }

    @Test
    void emptyUrl_rejected() {
        assertThrows(PeerUrlValidationException.class, () -> PeerUrlValidator.validate("  ", HTTPS_ONLY));
    }
}
