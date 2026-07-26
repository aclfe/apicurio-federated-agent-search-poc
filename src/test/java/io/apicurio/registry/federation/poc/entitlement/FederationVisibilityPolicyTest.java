package io.apicurio.registry.federation.poc.entitlement;

import io.apicurio.registry.federation.poc.a2a.AgentSearchFilters;
import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.fanout.PeerQueryPlan;
import io.apicurio.registry.federation.poc.fanout.PeerQueryPlan.Surface;
import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exhaustively checks the trust-boundary decision (#8424 design fork #3): under the default trust
 * model the coordinator must never touch a peer's entitlement-aware search surface nor forward a
 * token, regardless of what the peer can do.
 */
class FederationVisibilityPolicyTest {

    private final FederationVisibilityPolicy policy = new FederationVisibilityPolicy();

    private static AgentSearchRequest structuredRequest() {
        AgentSearchFilters f = new AgentSearchFilters();
        f.setSkills(List.of("translate"));
        AgentSearchRequest req = new AgentSearchRequest();
        req.setFilters(f);
        return req;
    }

    @Test
    void publicOnly_capablePeer_stillUsesPublicSurfaceAndPostFilters() {
        PeerQueryPlan plan = policy.plan(FederationTrustModel.PUBLIC_ONLY,
                PeerSearchCapability.STRUCTURED_SERVER_SIDE, structuredRequest());

        assertEquals(Surface.PUBLIC, plan.surface());
        assertFalse(plan.forwardToken(), "public-only must never forward the caller token");
        assertTrue(plan.postFilterLocally(), "structured criteria must be filtered locally");
    }

    @Test
    void publicOnly_noCriteria_noLocalPostFilter() {
        PeerQueryPlan plan = policy.plan(FederationTrustModel.PUBLIC_ONLY,
                PeerSearchCapability.PUBLIC_ONLY, new AgentSearchRequest());

        assertEquals(Surface.PUBLIC, plan.surface());
        assertFalse(plan.postFilterLocally());
    }

    @Test
    void tokenPassthrough_structuredPeer_delegatesServerSide() {
        PeerQueryPlan plan = policy.plan(FederationTrustModel.TOKEN_PASSTHROUGH,
                PeerSearchCapability.STRUCTURED_SERVER_SIDE, structuredRequest());

        assertEquals(Surface.SEARCH, plan.surface());
        assertTrue(plan.forwardToken());
        assertFalse(plan.postFilterLocally());
    }

    @Test
    void tokenPassthrough_publicOnlyPeer_fallsBackToPublicPlusLocal() {
        PeerQueryPlan plan = policy.plan(FederationTrustModel.TOKEN_PASSTHROUGH,
                PeerSearchCapability.PUBLIC_ONLY, structuredRequest());

        assertEquals(Surface.PUBLIC, plan.surface());
        assertTrue(plan.forwardToken());
        assertTrue(plan.postFilterLocally());
    }

    @Test
    void tokenPassthrough_unknownPeer_neverUsesSearchSurface() {
        PeerQueryPlan plan = policy.plan(FederationTrustModel.TOKEN_PASSTHROUGH,
                PeerSearchCapability.UNKNOWN, structuredRequest());

        assertEquals(Surface.PUBLIC, plan.surface());
    }
}
