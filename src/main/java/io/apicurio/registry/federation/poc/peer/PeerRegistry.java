package io.apicurio.registry.federation.poc.peer;

import java.time.Instant;

/**
 * A configured peer registry (#8573). Persisted in the {@code peer_registry} table.
 *
 * <p>Credentials are referenced, never embedded: {@link #credentialSecretRef} names an out-of-band
 * secret rather than carrying the secret value. This keeps credentials out of the KafkaSQL journal
 * topic and the gitops backing repository when the row is replicated. See
 * {@code credential/PeerCredentialResolver}.
 */
public class PeerRegistry {

    private String id;
    private String name;
    private String url;
    private boolean enabled;
    private int priority;
    private String credentialSecretRef;
    private Instant createdOn;

    public PeerRegistry() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public String getCredentialSecretRef() {
        return credentialSecretRef;
    }

    public void setCredentialSecretRef(String credentialSecretRef) {
        this.credentialSecretRef = credentialSecretRef;
    }

    public Instant getCreatedOn() {
        return createdOn;
    }

    public void setCreatedOn(Instant createdOn) {
        this.createdOn = createdOn;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final PeerRegistry peer = new PeerRegistry();

        public Builder id(String id) {
            peer.id = id;
            return this;
        }

        public Builder name(String name) {
            peer.name = name;
            return this;
        }

        public Builder url(String url) {
            peer.url = url;
            return this;
        }

        public Builder enabled(boolean enabled) {
            peer.enabled = enabled;
            return this;
        }

        public Builder priority(int priority) {
            peer.priority = priority;
            return this;
        }

        public Builder credentialSecretRef(String credentialSecretRef) {
            peer.credentialSecretRef = credentialSecretRef;
            return this;
        }

        public Builder createdOn(Instant createdOn) {
            peer.createdOn = createdOn;
            return this;
        }

        public PeerRegistry build() {
            return peer;
        }
    }
}
