package io.apicurio.registry.federation.poc.a2a;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Mirror of the registry's {@code io.apicurio.registry.a2a.rest.beans.AgentInterface}.
 * The {@code url} is the agent's canonical A2A endpoint; the fan-out coordinator uses it as the
 * cross-instance identity key when de-duplicating results (see fanout/ResultMerger).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AgentInterface {

    private String url;
    private String protocolBinding;
    private String protocolVersion;
    private String tenant;

    public AgentInterface() {
    }

    public AgentInterface(String url, String protocolBinding, String protocolVersion) {
        this.url = url;
        this.protocolBinding = protocolBinding;
        this.protocolVersion = protocolVersion;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getProtocolBinding() {
        return protocolBinding;
    }

    public void setProtocolBinding(String protocolBinding) {
        this.protocolBinding = protocolBinding;
    }

    public String getProtocolVersion() {
        return protocolVersion;
    }

    public void setProtocolVersion(String protocolVersion) {
        this.protocolVersion = protocolVersion;
    }

    public String getTenant() {
        return tenant;
    }

    public void setTenant(String tenant) {
        this.tenant = tenant;
    }
}
