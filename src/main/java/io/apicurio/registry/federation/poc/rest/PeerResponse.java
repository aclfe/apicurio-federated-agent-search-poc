package io.apicurio.registry.federation.poc.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.apicurio.registry.federation.poc.peer.PeerRegistry;

/**
 * Peer configuration as returned by the API. Exposes the credential <em>reference</em> only; the
 * resolved secret value is never serialized.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PeerResponse {

    private String id;
    private String name;
    private String url;
    private boolean enabled;
    private int priority;
    private String credentialSecretRef;
    private String createdOn;

    public static PeerResponse from(PeerRegistry peer) {
        PeerResponse r = new PeerResponse();
        r.id = peer.getId();
        r.name = peer.getName();
        r.url = peer.getUrl();
        r.enabled = peer.isEnabled();
        r.priority = peer.getPriority();
        r.credentialSecretRef = peer.getCredentialSecretRef();
        r.createdOn = peer.getCreatedOn() == null ? null : peer.getCreatedOn().toString();
        return r;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getUrl() {
        return url;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getPriority() {
        return priority;
    }

    public String getCredentialSecretRef() {
        return credentialSecretRef;
    }

    public String getCreatedOn() {
        return createdOn;
    }
}
