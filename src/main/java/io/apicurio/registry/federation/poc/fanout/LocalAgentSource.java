package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stands in for the local registry's own agent search. In the real feature this is a direct call to
 * {@code WellKnownResourceImpl.searchAgentsAdvanced(...)} against local storage; the coordinator
 * treats the local registry as just another source in the fan-out so local and peer results merge
 * and de-duplicate uniformly.
 *
 * <p>The POC keeps an in-memory agent set that the demo and tests seed, and applies the same
 * {@link LocalPostFilter} the peer path uses, so local filtering behaves identically.
 */
@ApplicationScoped
public class LocalAgentSource {

    @Inject
    LocalPostFilter localPostFilter;

    private final List<AgentSearchResult> agents = new CopyOnWriteArrayList<>();

    public void register(AgentSearchResult agent) {
        agents.add(agent);
    }

    public void clear() {
        agents.clear();
    }

    public List<AgentSearchResult> search(AgentSearchRequest request) {
        return localPostFilter.apply(List.copyOf(agents), request);
    }
}
