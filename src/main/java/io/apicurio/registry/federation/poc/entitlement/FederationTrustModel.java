package io.apicurio.registry.federation.poc.entitlement;

import java.util.Locale;

/**
 * Trust model for querying peers across an authorization boundary (design fork #3 on #8424).
 *
 * <p>The registry's local agent search evaluates the caller's identity and group access against the
 * <em>local</em> RBAC ({@code WellKnownResourceImpl.filterDtosByVisibility}). A peer cannot make that
 * evaluation: the caller's group claims come from the calling instance's IdP, not the peer's. This
 * enum names the two ways to resolve that.
 */
public enum FederationTrustModel {

    /**
     * Default. The coordinator only ever asks a peer for its <em>public</em> agents
     * ({@code /.well-known/agents/public}), which need no cross-instance entitlement evaluation.
     * Entitled and private agents never cross the boundary. This makes the public surface the
     * de-facto federation surface and is safe with zero shared trust.
     */
    PUBLIC_ONLY,

    /**
     * The coordinator forwards the caller's bearer token to the peer, and the peer evaluates
     * entitlements against it. Requires a shared IdP (or token federation) so the peer can trust
     * and interpret the token. Only then may a peer return entitled/private agents.
     */
    TOKEN_PASSTHROUGH;

    public static FederationTrustModel fromConfig(String value) {
        if (value == null) {
            return PUBLIC_ONLY;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "token-passthrough", "token_passthrough" -> TOKEN_PASSTHROUGH;
            default -> PUBLIC_ONLY;
        };
    }
}
