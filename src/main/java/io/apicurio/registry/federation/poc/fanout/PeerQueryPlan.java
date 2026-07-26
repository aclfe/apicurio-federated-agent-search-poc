package io.apicurio.registry.federation.poc.fanout;

/**
 * The decision of how to query one peer for a given request: which surface to hit, whether to
 * forward the caller's token, and whether the coordinator must filter the peer's response locally.
 * Produced by {@code entitlement/FederationVisibilityPolicy}.
 */
public class PeerQueryPlan {

    public enum Surface {
        /** {@code GET /.well-known/agents/public}: returns only public agents, unfiltered. */
        PUBLIC,
        /** {@code POST /.well-known/agents/search}: server-side structured search. */
        SEARCH
    }

    private final Surface surface;
    private final boolean forwardToken;
    private final boolean postFilterLocally;

    public PeerQueryPlan(Surface surface, boolean forwardToken, boolean postFilterLocally) {
        this.surface = surface;
        this.forwardToken = forwardToken;
        this.postFilterLocally = postFilterLocally;
    }

    public Surface surface() {
        return surface;
    }

    public boolean forwardToken() {
        return forwardToken;
    }

    public boolean postFilterLocally() {
        return postFilterLocally;
    }
}
