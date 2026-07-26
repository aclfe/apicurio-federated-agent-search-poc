package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentCapabilities;
import io.apicurio.registry.federation.poc.a2a.AgentSearchFilters;
import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Applies an {@link AgentSearchRequest} to an already-fetched result list in memory.
 *
 * <p>This is the graceful-degradation half of design fork #1: when a peer cannot apply the
 * structured filters server-side (SQL-backed, no Elasticsearch, or an older version), the
 * coordinator fetches that peer's public agent list and narrows it here, against the same fields
 * the real {@code WellKnownResourceImpl} maps to {@code SearchFilter.ofStructure(...)}. The final
 * result set is identical to what a structured-capable peer would have returned; only where the work
 * happened differs.
 */
@ApplicationScoped
public class LocalPostFilter {

    public List<AgentSearchResult> apply(List<AgentSearchResult> agents, AgentSearchRequest request) {
        if (request == null) {
            return agents;
        }
        String query = request.getQuery();
        AgentSearchFilters f = request.getFilters();
        return agents.stream()
                .filter(a -> matchesQuery(a, query))
                .filter(a -> matchesFilters(a, f))
                .toList();
    }

    private boolean matchesQuery(AgentSearchResult a, String query) {
        if (query == null || query.isBlank()) {
            return true;
        }
        String needle = query.trim().replace("*", "").toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return true;
        }
        return contains(a.getName(), needle) || contains(a.getArtifactId(), needle)
                || contains(a.getDescription(), needle);
    }

    private boolean matchesFilters(AgentSearchResult a, AgentSearchFilters f) {
        if (f == null) {
            return true;
        }
        List<String> skills = a.getSkills() == null ? List.of() : a.getSkills();

        if (f.getSkills() != null) {
            for (String skill : f.getSkills()) {
                if (!skills.contains(skill)) {
                    return false;
                }
            }
        }
        if (f.getCapabilities() != null) {
            for (Map.Entry<String, Boolean> e : f.getCapabilities().entrySet()) {
                if (capabilityValue(a.getCapabilities(), e.getKey()) != Boolean.TRUE.equals(e.getValue())) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean capabilityValue(AgentCapabilities caps, String key) {
        if (caps == null) {
            return false;
        }
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "streaming" -> Boolean.TRUE.equals(caps.getStreaming());
            case "pushnotifications", "push-notifications" -> Boolean.TRUE.equals(caps.getPushNotifications());
            default -> false;
        };
    }

    private boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(needle);
    }
}
