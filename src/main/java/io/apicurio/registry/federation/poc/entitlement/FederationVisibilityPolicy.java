package io.apicurio.registry.federation.poc.entitlement;

import io.apicurio.registry.federation.poc.a2a.AgentSearchRequest;
import io.apicurio.registry.federation.poc.fanout.PeerQueryPlan;
import io.apicurio.registry.federation.poc.fanout.PeerQueryPlan.Surface;
import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Decides, per peer, which surface to query and whether to filter locally, based on the trust model
 * and the peer's advertised search capability. This is the enforcement point for design fork #3:
 * under the default trust model, entitled/private agents can never cross the boundary because the
 * coordinator only ever touches the public surface.
 *
 * <p>Pure and side-effect-free so the boundary rules can be unit-tested exhaustively.
 */
@ApplicationScoped
public class FederationVisibilityPolicy {

    public PeerQueryPlan plan(FederationTrustModel trust, PeerSearchCapability capability,
            AgentSearchRequest request) {
        boolean hasCriteria = request != null && request.hasCriteria();

        if (trust == FederationTrustModel.TOKEN_PASSTHROUGH) {
            // The caller's token is forwarded, so the peer can evaluate entitlements itself. If it can
            // filter server-side, let it; otherwise fall back to public + local narrowing.
            if (capability == PeerSearchCapability.STRUCTURED_SERVER_SIDE) {
                return new PeerQueryPlan(Surface.SEARCH, true, false);
            }
            return new PeerQueryPlan(Surface.PUBLIC, true, hasCriteria);
        }

        // PUBLIC_ONLY (default): never forward a token, never touch the entitlement-aware search
        // surface. Always fetch the public list and narrow it locally.
        return new PeerQueryPlan(Surface.PUBLIC, false, hasCriteria);
    }
}
