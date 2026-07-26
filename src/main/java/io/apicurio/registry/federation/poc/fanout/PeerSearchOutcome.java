package io.apicurio.registry.federation.poc.fanout;

/**
 * Per-source result status reported back to the caller in the federated response. Distinguishing
 * "peer unreachable" from "no matches" was an explicit requirement on #8424; the coordinator returns
 * an overall 200 and lets each source carry its own status.
 */
public enum PeerSearchOutcome {

    /** The source answered and any filtering was applied at the source. */
    OK,

    /** The source answered its public list; structured filters were applied locally afterwards. */
    DEGRADED,

    /** The source did not answer before the deadline. */
    TIMEOUT,

    /** The source could not be reached (connection refused, DNS failure, TLS error). */
    UNREACHABLE,

    /** The source was skipped because its circuit breaker is open. */
    CIRCUIT_OPEN,

    /** The source answered with an error status or an unparseable body. */
    ERROR;

    /** Whether this source contributed results to the merge. */
    public boolean contributed() {
        return this == OK || this == DEGRADED;
    }
}
