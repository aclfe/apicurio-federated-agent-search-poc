package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentInterface;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Merges the contributions from every source into one de-duplicated result list.
 *
 * <p>Two results are "the same agent" when they share an identity key: the agent's canonical A2A
 * interface URL, or its name when no interface URL is present. When the same agent appears on more
 * than one source, {@link DedupStrategy} decides which copy survives. This answers the dedupe
 * question raised on #8424 deterministically instead of returning near-duplicate rows.
 */
@ApplicationScoped
public class ResultMerger {

    /**
     * @param results   per-source outcomes (order carries no meaning; precedence comes from the strategy)
     * @param strategy  how to resolve duplicates
     * @return the merged, de-duplicated agent list
     */
    public List<AgentSearchResult> merge(List<PeerQueryResult> results, DedupStrategy strategy) {
        Map<String, Candidate> byIdentity = new LinkedHashMap<>();
        for (PeerQueryResult source : results) {
            if (!source.getOutcome().contributed()) {
                continue;
            }
            for (AgentSearchResult agent : source.getAgents()) {
                String key = identityKey(agent);
                Candidate incoming = new Candidate(agent, source);
                byIdentity.merge(key, incoming, (existing, fresh) ->
                        wins(fresh, existing, strategy) ? fresh : existing);
            }
        }
        List<AgentSearchResult> merged = new ArrayList<>(byIdentity.size());
        for (Candidate c : byIdentity.values()) {
            merged.add(c.agent);
        }
        return merged;
    }

    static String identityKey(AgentSearchResult agent) {
        if (agent.getSupportedInterfaces() != null) {
            for (AgentInterface iface : agent.getSupportedInterfaces()) {
                if (iface.getUrl() != null && !iface.getUrl().isBlank()) {
                    return "url:" + iface.getUrl().trim().toLowerCase(Locale.ROOT);
                }
            }
        }
        String name = agent.getName() == null ? "" : agent.getName().trim().toLowerCase(Locale.ROOT);
        return "name:" + name;
    }

    private boolean wins(Candidate challenger, Candidate incumbent, DedupStrategy strategy) {
        return switch (strategy) {
            case LOCAL_FIRST -> challenger.source.isLocal() && !incumbent.source.isLocal();
            case PEER_PRIORITY -> challenger.source.getPriority() < incumbent.source.getPriority();
            case MOST_RECENT -> challenger.agent.getCreatedOn() > incumbent.agent.getCreatedOn();
        };
    }

    private record Candidate(AgentSearchResult agent, PeerQueryResult source) {
    }
}
