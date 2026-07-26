package io.apicurio.registry.federation.poc.rest;

import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;

import java.util.List;

/**
 * Response body of {@code POST /apis/registry/v3/search/federated}. Extends the shape of the
 * registry's {@code AgentSearchResults} ({@code count} + {@code agents}) with a {@code peers} block
 * carrying each source's status, so partial results are self-describing.
 */
public class FederatedSearchResults {

    private long count;
    private List<AgentSearchResult> agents;
    private List<PeerSearchStatus> peers;

    public FederatedSearchResults() {
    }

    public FederatedSearchResults(long count, List<AgentSearchResult> agents, List<PeerSearchStatus> peers) {
        this.count = count;
        this.agents = agents;
        this.peers = peers;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }

    public List<AgentSearchResult> getAgents() {
        return agents;
    }

    public void setAgents(List<AgentSearchResult> agents) {
        this.agents = agents;
    }

    public List<PeerSearchStatus> getPeers() {
        return peers;
    }

    public void setPeers(List<PeerSearchStatus> peers) {
        this.peers = peers;
    }
}
