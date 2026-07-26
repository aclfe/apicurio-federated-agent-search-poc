package io.apicurio.registry.federation.poc.a2a;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Mirror of the registry's {@code io.apicurio.registry.a2a.rest.beans.AgentSearchResults}.
 * This is the exact shape a peer returns from {@code GET /.well-known/agents/public} and
 * {@code POST /.well-known/agents/search}, so the fan-out client speaks the real wire contract.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AgentSearchResults {

    private long count;
    private List<AgentSearchResult> agents;

    public AgentSearchResults() {
    }

    public AgentSearchResults(long count, List<AgentSearchResult> agents) {
        this.count = count;
        this.agents = agents;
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
}
