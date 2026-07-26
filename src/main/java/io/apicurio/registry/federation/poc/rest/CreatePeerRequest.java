package io.apicurio.registry.federation.poc.rest;

/**
 * Body of {@code POST /apis/registry/v3/admin/peers}. Note there is no credential field: only a
 * reference to an out-of-band secret ({@code credentialSecretRef}).
 */
public class CreatePeerRequest {

    private String name;
    private String url;
    private Boolean enabled;
    private Integer priority;
    private String credentialSecretRef;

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

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public Integer getPriority() {
        return priority;
    }

    public void setPriority(Integer priority) {
        this.priority = priority;
    }

    public String getCredentialSecretRef() {
        return credentialSecretRef;
    }

    public void setCredentialSecretRef(String credentialSecretRef) {
        this.credentialSecretRef = credentialSecretRef;
    }
}
