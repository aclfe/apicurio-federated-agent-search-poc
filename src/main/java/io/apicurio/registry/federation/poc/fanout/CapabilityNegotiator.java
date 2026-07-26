package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.peer.PeerRegistry;
import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves and caches each peer's search capability. Probing a peer's Agent Card on every request
 * would double the round-trips, so results are cached for a short TTL; capability changes only when
 * a peer is upgraded or reindexed, so a brief staleness window is acceptable.
 */
@ApplicationScoped
public class CapabilityNegotiator {

    private static final long CACHE_TTL_MS = 60_000L;

    @Inject
    PeerHealthProbe probe;

    private final Map<String, CachedCapability> cache = new ConcurrentHashMap<>();

    public PeerSearchCapability capabilityOf(PeerRegistry peer) {
        String cacheKey = peer.getId() + "@" + peer.getUrl();
        CachedCapability cached = cache.get(cacheKey);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.probedAt < CACHE_TTL_MS) {
            return cached.capability;
        }
        PeerSearchCapability capability = probe.probe(peer);
        cache.put(cacheKey, new CachedCapability(capability, now));
        return capability;
    }

    /** Test helper: drop cached capabilities so the next call re-probes. */
    public void invalidateAll() {
        cache.clear();
    }

    private record CachedCapability(PeerSearchCapability capability, long probedAt) {
    }
}
