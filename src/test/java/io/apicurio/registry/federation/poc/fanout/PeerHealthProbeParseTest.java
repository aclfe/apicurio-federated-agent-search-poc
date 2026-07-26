package io.apicurio.registry.federation.poc.fanout;

import io.apicurio.registry.federation.poc.peer.PeerSearchCapability;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies A2A-native capability discovery: the agent-search extension on a peer's Agent Card is read
 * correctly, and anything else degrades conservatively to public-only (never silently structured).
 */
class PeerHealthProbeParseTest {

    private final PeerHealthProbe probe = new PeerHealthProbe();

    @Test
    void structuredExtension_advertisesServerSideSearch() {
        String card = """
                {"name":"Peer","capabilities":{"extensions":[
                  {"uri":"https://apicur.io/a2a/ext/agent-search","params":{"structuredFilters":true}}]}}
                """;
        assertEquals(PeerSearchCapability.STRUCTURED_SERVER_SIDE, probe.parseCapability(card));
    }

    @Test
    void extensionWithStructuredFalse_isPublicOnly() {
        String card = """
                {"name":"Peer","capabilities":{"extensions":[
                  {"uri":"https://apicur.io/a2a/ext/agent-search","params":{"structuredFilters":false}}]}}
                """;
        assertEquals(PeerSearchCapability.PUBLIC_ONLY, probe.parseCapability(card));
    }

    @Test
    void cardWithoutExtension_isPublicOnly() {
        String card = "{\"name\":\"Peer\",\"capabilities\":{\"streaming\":false}}";
        assertEquals(PeerSearchCapability.PUBLIC_ONLY, probe.parseCapability(card));
    }

    @Test
    void malformedCard_isUnknown() {
        assertEquals(PeerSearchCapability.UNKNOWN, probe.parseCapability("not json"));
    }
}
