package io.apicurio.registry.federation.poc.fanout;

import java.util.Locale;

/**
 * How the coordinator collapses the same logical agent seen on more than one source
 * (the dedupe question raised on #8424). Identity is the agent's canonical A2A interface URL,
 * falling back to its name; see {@link ResultMerger}.
 */
public enum DedupStrategy {

    /** A copy from the local registry wins over any peer copy; otherwise falls back to priority. */
    LOCAL_FIRST,

    /** The copy from the source with the lowest {@code priority} value wins (local is highest priority). */
    PEER_PRIORITY,

    /** The copy with the newest {@code createdOn} wins. */
    MOST_RECENT;

    public static DedupStrategy fromConfig(String value) {
        if (value == null) {
            return LOCAL_FIRST;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "peer-priority", "peer_priority" -> PEER_PRIORITY;
            case "most-recent", "most_recent" -> MOST_RECENT;
            default -> LOCAL_FIRST;
        };
    }
}
