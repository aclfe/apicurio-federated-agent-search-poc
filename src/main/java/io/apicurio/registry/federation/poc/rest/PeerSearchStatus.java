package io.apicurio.registry.federation.poc.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.apicurio.registry.federation.poc.fanout.PeerQueryResult;

/**
 * Per-source status entry in a federated response. This is the "per-peer status block" design fork
 * #2 asked for: the caller can tell OK from DEGRADED from TIMEOUT from UNREACHABLE, and see how many
 * agents each source contributed and how long it took.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PeerSearchStatus {

    private String sourceId;
    private String name;
    private String url;
    private boolean local;
    private String outcome;
    private int matched;
    private long latencyMs;
    private String message;

    public static PeerSearchStatus from(PeerQueryResult result) {
        PeerSearchStatus s = new PeerSearchStatus();
        s.sourceId = result.getSourceId();
        s.name = result.getSourceName();
        s.url = result.getSourceUrl();
        s.local = result.isLocal();
        s.outcome = result.getOutcome().name();
        s.matched = result.matched();
        s.latencyMs = result.getLatencyMs();
        s.message = result.getMessage();
        return s;
    }

    public String getSourceId() {
        return sourceId;
    }

    public String getName() {
        return name;
    }

    public String getUrl() {
        return url;
    }

    public boolean isLocal() {
        return local;
    }

    public String getOutcome() {
        return outcome;
    }

    public int getMatched() {
        return matched;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public String getMessage() {
        return message;
    }
}
