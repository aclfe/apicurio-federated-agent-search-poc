package io.apicurio.registry.federation.poc.rest;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.Map;

/**
 * Maps a {@link PeerUrlValidationException} to a 400 with a small, caller-safe JSON body. Follows the
 * registry rule that error responses never expose internal exceptions or stack traces.
 */
@Provider
public class PeerUrlValidationExceptionMapper implements ExceptionMapper<PeerUrlValidationException> {

    @Override
    public Response toResponse(PeerUrlValidationException exception) {
        return Response.status(Response.Status.BAD_REQUEST)
                .entity(Map.of("code", "INVALID_PEER_URL", "message", exception.getMessage()))
                .build();
    }
}
