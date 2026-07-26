package io.apicurio.registry.federation.poc.peer;

/**
 * What a peer can do when asked for a structured agent search, discovered by probing its Agent Card
 * (see fanout/PeerHealthProbe). This is the crux of design fork #1: peers are heterogeneous.
 */
public enum PeerSearchCapability {

    /**
     * The peer advertises server-side structured filtering (Elasticsearch-backed). The coordinator
     * forwards the full {@code AgentSearchRequest} to {@code POST /.well-known/agents/search}.
     */
    STRUCTURED_SERVER_SIDE,

    /**
     * The peer can only return its public agent list (SQL-backed with no structured-filter support,
     * or an older version). The coordinator fetches {@code GET /.well-known/agents/public} and
     * applies the structured filters locally (see fanout/LocalPostFilter). Results are marked
     * {@code DEGRADED}.
     */
    PUBLIC_ONLY,

    /**
     * The peer's capabilities could not be determined (card unreachable or unparseable). Treated
     * as {@link #PUBLIC_ONLY} conservatively so a structured query never silently drops the peer.
     */
    UNKNOWN
}
