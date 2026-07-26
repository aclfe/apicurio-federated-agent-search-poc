package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentCapabilities;
import io.apicurio.registry.federation.poc.a2a.AgentSearchFilters;
import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies that local post-filtering (the graceful-degradation path for peers that cannot filter
 * server-side) narrows results by the same criteria the real registry maps to structured filters.
 */
class LocalPostFilterTest {

    private final LocalPostFilter filter = new LocalPostFilter();

    private static AgentSearchResult agent(String name, List<String> skills, boolean streaming) {
        return AgentSearchResult.builder()
                .name(name)
                .artifactId(name.toLowerCase())
                .description(name + " agent")
                .skills(skills)
                .capabilities(new AgentCapabilities(streaming, false))
                .build();
    }

    private final List<AgentSearchResult> corpus = List.of(
            agent("Translator", List.of("translate", "detect-language"), true),
            agent("Summarizer", List.of("summarize"), false),
            agent("Orders", List.of("lookup"), true));

    @Test
    void filtersBySingleSkill() {
        AgentSearchFilters f = new AgentSearchFilters();
        f.setSkills(List.of("translate"));
        AgentSearchRequest req = new AgentSearchRequest();
        req.setFilters(f);

        List<AgentSearchResult> result = filter.apply(corpus, req);

        assertEquals(1, result.size());
        assertEquals("Translator", result.get(0).getName());
    }

    @Test
    void requiresAllRequestedSkills() {
        AgentSearchFilters f = new AgentSearchFilters();
        f.setSkills(List.of("translate", "summarize"));
        AgentSearchRequest req = new AgentSearchRequest();
        req.setFilters(f);

        assertEquals(0, filter.apply(corpus, req).size());
    }

    @Test
    void filtersByStreamingCapability() {
        AgentSearchFilters f = new AgentSearchFilters();
        f.setCapabilities(Map.of("streaming", true));
        AgentSearchRequest req = new AgentSearchRequest();
        req.setFilters(f);

        List<AgentSearchResult> result = filter.apply(corpus, req);

        assertEquals(2, result.size());
    }

    @Test
    void filtersByTextQuery() {
        AgentSearchRequest req = new AgentSearchRequest();
        req.setQuery("orders");

        List<AgentSearchResult> result = filter.apply(corpus, req);

        assertEquals(1, result.size());
        assertEquals("Orders", result.get(0).getName());
    }

    @Test
    void noCriteriaReturnsAll() {
        assertEquals(3, filter.apply(corpus, new AgentSearchRequest()).size());
    }
}
