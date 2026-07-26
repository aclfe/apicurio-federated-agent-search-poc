package io.apicurio.registry.federation.poc.rest;

import io.apicurio.registry.federation.poc.peer.PeerRegistry;
import io.apicurio.registry.federation.poc.peer.PeerRegistryStore;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Peer registry management API (#8574): {@code /apis/registry/v3/admin/peers}.
 *
 * <p>These are administrative operations. In the real registry each method would carry
 * {@code @Authorized(level = AuthorizedLevel.Admin)} (the annotation the existing v3 admin resources
 * use); the POC documents that requirement rather than wiring a full OIDC stack. Every write
 * validates the peer URL through {@link PeerUrlValidator} first.
 */
@Path("/apis/registry/v3/admin/peers")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PeersResource {

    private static final int DEFAULT_PRIORITY = 10;

    @Inject
    PeerRegistryStore store;

    @Inject
    PeerUrlValidator urlValidator;

    @GET
    public List<PeerResponse> list() {
        return store.list().stream().map(PeerResponse::from).toList();
    }

    @GET
    @Path("/{peerId}")
    public Response get(@PathParam("peerId") String peerId) {
        return store.get(peerId)
                .map(peer -> Response.ok(PeerResponse.from(peer)).build())
                .orElseGet(() -> notFound(peerId));
    }

    @POST
    public Response create(CreatePeerRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new PeerUrlValidationException("Peer name must not be empty");
        }
        urlValidator.validate(request.getUrl());

        PeerRegistry peer = PeerRegistry.builder()
                .id(UUID.randomUUID().toString())
                .name(request.getName().trim())
                .url(request.getUrl().trim())
                .enabled(request.getEnabled() == null || request.getEnabled())
                .priority(request.getPriority() == null ? DEFAULT_PRIORITY : request.getPriority())
                .credentialSecretRef(request.getCredentialSecretRef())
                .createdOn(Instant.now())
                .build();

        store.create(peer);
        return Response.status(Response.Status.CREATED).entity(PeerResponse.from(peer)).build();
    }

    @PUT
    @Path("/{peerId}")
    public Response update(@PathParam("peerId") String peerId, CreatePeerRequest request) {
        PeerRegistry existing = store.get(peerId).orElse(null);
        if (existing == null) {
            return notFound(peerId);
        }
        if (request.getUrl() != null) {
            urlValidator.validate(request.getUrl());
            existing.setUrl(request.getUrl().trim());
        }
        if (request.getName() != null && !request.getName().isBlank()) {
            existing.setName(request.getName().trim());
        }
        if (request.getEnabled() != null) {
            existing.setEnabled(request.getEnabled());
        }
        if (request.getPriority() != null) {
            existing.setPriority(request.getPriority());
        }
        if (request.getCredentialSecretRef() != null) {
            existing.setCredentialSecretRef(request.getCredentialSecretRef());
        }
        store.update(existing);
        return Response.ok(PeerResponse.from(existing)).build();
    }

    @DELETE
    @Path("/{peerId}")
    public Response delete(@PathParam("peerId") String peerId) {
        return store.delete(peerId) ? Response.noContent().build() : notFound(peerId);
    }

    private Response notFound(String peerId) {
        return Response.status(Response.Status.NOT_FOUND)
                .entity(java.util.Map.of("code", "PEER_NOT_FOUND",
                        "message", "No peer registry with id " + peerId))
                .build();
    }
}
