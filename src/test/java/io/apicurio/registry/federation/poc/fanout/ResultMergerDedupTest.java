package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.a2a.AgentInterface;
import io.apicurio.registry.federation.poc.a2a.AgentSearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the dedupe decision (the question raised on #8424): the same agent seen on multiple
 * sources collapses to exactly one row, chosen deterministically by strategy.
 */
class ResultMergerDedupTest {

    private final ResultMerger merger = new ResultMerger();

    private static AgentSearchResult agent(String name, String ifaceUrl, String owner, long createdOn) {
        return AgentSearchResult.builder()
                .name(name)
                .owner(owner)
                .createdOn(createdOn)
                .supportedInterfaces(List.of(new AgentInterface(ifaceUrl, "http+json", "1.0")))
                .build();
    }

    @Test
    void localFirst_localCopyWins() {
        PeerQueryResult local = PeerQueryResult.local("local", PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "local-owner", 100)), 1);
        PeerQueryResult peer = PeerQueryResult.peer("p1", "Peer 1", "http://p1", 1, PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "peer-owner", 200)), 5, null);

        List<AgentSearchResult> merged = merger.merge(List.of(local, peer), DedupStrategy.LOCAL_FIRST);

        assertEquals(1, merged.size());
        assertEquals("local-owner", merged.get(0).getOwner());
    }

    @Test
    void peerPriority_lowestPriorityValueWins() {
        PeerQueryResult high = PeerQueryResult.peer("p1", "Peer 1", "http://p1", 1, PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "owner-prio-1", 100)), 5, null);
        PeerQueryResult low = PeerQueryResult.peer("p2", "Peer 2", "http://p2", 9, PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "owner-prio-9", 100)), 5, null);

        List<AgentSearchResult> merged = merger.merge(List.of(low, high), DedupStrategy.PEER_PRIORITY);

        assertEquals(1, merged.size());
        assertEquals("owner-prio-1", merged.get(0).getOwner());
    }

    @Test
    void mostRecent_newestCreatedOnWins() {
        PeerQueryResult older = PeerQueryResult.peer("p1", "Peer 1", "http://p1", 1, PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "old", 100)), 5, null);
        PeerQueryResult newer = PeerQueryResult.peer("p2", "Peer 2", "http://p2", 2, PeerSearchOutcome.OK,
                List.of(agent("Shared", "https://a/x", "new", 999)), 5, null);

        List<AgentSearchResult> merged = merger.merge(List.of(older, newer), DedupStrategy.MOST_RECENT);

        assertEquals(1, merged.size());
        assertEquals("new", merged.get(0).getOwner());
    }

    @Test
    void distinctAgents_allKept() {
        PeerQueryResult peer = PeerQueryResult.peer("p1", "Peer 1", "http://p1", 1, PeerSearchOutcome.OK,
                List.of(agent("A", "https://a/1", "o", 1), agent("B", "https://a/2", "o", 1)), 5, null);
        PeerQueryResult local = PeerQueryResult.local("local", PeerSearchOutcome.OK,
                List.of(agent("C", "https://a/3", "o", 1)), 1);

        List<AgentSearchResult> merged = merger.merge(List.of(peer, local), DedupStrategy.LOCAL_FIRST);

        assertEquals(3, merged.size());
    }

    @Test
    void nonContributingSources_ignored() {
        PeerQueryResult unreachable = PeerQueryResult.peer("p1", "Peer 1", "http://p1", 1,
                PeerSearchOutcome.UNREACHABLE, List.of(), 5, "down");
        PeerQueryResult ok = PeerQueryResult.peer("p2", "Peer 2", "http://p2", 2, PeerSearchOutcome.OK,
                List.of(agent("A", "https://a/1", "o", 1)), 5, null);

        List<AgentSearchResult> merged = merger.merge(List.of(unreachable, ok), DedupStrategy.LOCAL_FIRST);

        assertEquals(1, merged.size());
        assertEquals("A", merged.get(0).getName());
    }
}
