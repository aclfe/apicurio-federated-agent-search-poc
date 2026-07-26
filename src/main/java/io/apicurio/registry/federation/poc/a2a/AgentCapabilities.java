package io.apicurio.registry.federation.poc.a2a;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Mirror of the registry's {@code io.apicurio.registry.a2a.rest.beans.AgentCapabilities}
 * (trimmed to the fields the search surfaces carry).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AgentCapabilities {

    private Boolean streaming;
    private Boolean pushNotifications;

    public AgentCapabilities() {
    }

    public AgentCapabilities(Boolean streaming, Boolean pushNotifications) {
        this.streaming = streaming;
        this.pushNotifications = pushNotifications;
    }

    public Boolean getStreaming() {
        return streaming;
    }

    public void setStreaming(Boolean streaming) {
        this.streaming = streaming;
    }

    public Boolean getPushNotifications() {
        return pushNotifications;
    }

    public void setPushNotifications(Boolean pushNotifications) {
        this.pushNotifications = pushNotifications;
    }
}
