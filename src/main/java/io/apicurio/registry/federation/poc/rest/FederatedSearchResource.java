package io.apicurio.registry.federation.poc.rest;

import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import io.apicurio.registry.federation.poc.fanout.FederatedSearchOutcome;
import io.apicurio.registry.federation.poc.fanout.FederatedSearchService;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Optional;

/**
 * Federated agent search endpoint (#8575): {@code POST /apis/registry/v3/search/federated}.
 *
 * <p>Accepts the same {@code AgentSearchRequest} body as the local {@code POST /.well-known/agents/search},
 * fans it out to the local registry plus enabled peers, and returns the merged results plus a
 * per-source status block. Always returns 200 with whatever answered before the deadline.
 *
 * <p>In the real registry this method would carry {@code @Authorized(level = AuthorizedLevel.Read)}.
 * It runs {@code @Blocking} because the coordinator waits on the fan-out on a worker thread.
 */
@Path("/apis/registry/v3/search/federated")
public class FederatedSearchResource {

    @Inject
    FederatedSearchService searchService;

    @POST
    @Blocking
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public FederatedSearchResults search(AgentSearchRequest request,
            @QueryParam("includeLocal") @DefaultValue("true") boolean includeLocal,
            @HeaderParam("Authorization") String authorization) {

        AgentSearchRequest effective = request == null ? new AgentSearchRequest() : request;
        Optional<String> bearerToken = extractBearer(authorization);

        FederatedSearchOutcome outcome = searchService.search(effective, includeLocal, bearerToken);

        List<AgentSearchResult> merged = outcome.agents();
        long total = merged.size();

        int offset = Math.min(effective.getOffset(), merged.size());
        int toIndex = Math.min(offset + effective.getLimit(), merged.size());
        List<AgentSearchResult> page = merged.subList(offset, toIndex);

        List<PeerSearchStatus> peers = outcome.sources().stream().map(PeerSearchStatus::from).toList();
        return new FederatedSearchResults(total, page, peers);
    }

    private Optional<String> extractBearer(String authorization) {
        if (authorization == null) {
            return Optional.empty();
        }
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return Optional.of(trimmed.substring(7).trim());
        }
        return Optional.empty();
    }
}
