package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;

import java.util.List;

/**
 * The complete result of a federated search: the merged, de-duplicated agents plus the per-source
 * status list. The REST layer turns this into the response body; keeping it as a plain value object
 * lets the fan-out be unit-tested without going through HTTP.
 */
public class FederatedSearchOutcome {

    private final List<AgentSearchResult> agents;
    private final List<PeerQueryResult> sources;

    public FederatedSearchOutcome(List<AgentSearchResult> agents, List<PeerQueryResult> sources) {
        this.agents = agents;
        this.sources = sources;
    }

    public List<AgentSearchResult> agents() {
        return agents;
    }

    public List<PeerQueryResult> sources() {
        return sources;
    }
}
