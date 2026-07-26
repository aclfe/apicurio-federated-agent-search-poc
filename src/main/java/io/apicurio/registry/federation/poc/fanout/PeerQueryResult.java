package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;

import java.util.List;

/**
 * The outcome of querying one source (the local registry, or one peer) during a fan-out. Every peer
 * call resolves to one of these, including failures, so the coordinator never has to catch an
 * exception mid-merge and partial results are first-class.
 */
public class PeerQueryResult {

    private final String sourceId;
    private final String sourceName;
    private final String sourceUrl;
    private final boolean local;
    private final int priority;
    private final PeerSearchOutcome outcome;
    private final List<AgentSearchResult> agents;
    private final long latencyMs;
    private final String message;

    private PeerQueryResult(String sourceId, String sourceName, String sourceUrl, boolean local,
            int priority, PeerSearchOutcome outcome, List<AgentSearchResult> agents, long latencyMs,
            String message) {
        this.sourceId = sourceId;
        this.sourceName = sourceName;
        this.sourceUrl = sourceUrl;
        this.local = local;
        this.priority = priority;
        this.outcome = outcome;
        this.agents = agents == null ? List.of() : agents;
        this.latencyMs = latencyMs;
        this.message = message;
    }

    public static PeerQueryResult local(String name, PeerSearchOutcome outcome,
            List<AgentSearchResult> agents, long latencyMs) {
        // The local registry always wins ties: lowest possible priority value.
        return new PeerQueryResult("local", name, null, true, Integer.MIN_VALUE, outcome, agents,
                latencyMs, null);
    }

    public static PeerQueryResult peer(String id, String name, String url, int priority,
            PeerSearchOutcome outcome, List<AgentSearchResult> agents, long latencyMs, String message) {
        return new PeerQueryResult(id, name, url, false, priority, outcome, agents, latencyMs, message);
    }

    public String getSourceId() {
        return sourceId;
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public boolean isLocal() {
        return local;
    }

    public int getPriority() {
        return priority;
    }

    public PeerSearchOutcome getOutcome() {
        return outcome;
    }

    public List<AgentSearchResult> getAgents() {
        return agents;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public String getMessage() {
        return message;
    }

    public int matched() {
        return agents.size();
    }
}
