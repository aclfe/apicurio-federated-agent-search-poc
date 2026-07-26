package io.apicurio.registry.federation.poc.rest;

/**
 * Raised when a peer URL is rejected at registration. Carries only a caller-safe message, never
 * internal state; see {@link PeerUrlValidationExceptionMapper}.
 */
public class PeerUrlValidationException extends RuntimeException {

    public PeerUrlValidationException(String message) {
        super(message);
    }
}
