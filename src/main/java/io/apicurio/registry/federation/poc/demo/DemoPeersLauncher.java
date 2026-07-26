package io.apicurio.registry.federation.poc.demo;

import io.apicurio.registry.federation.poc.demo.MockPeerServer.Visibility;

import java.util.List;

/**
 * Starts a handful of mock peer registries on fixed ports for the manual demo, then prints the
 * {@code curl} commands to register them and run a federated search against the running coordinator.
 * This lets the README's live walkthrough work without needing several real registry instances.
 *
 * <pre>
 *   mvn quarkus:dev                        # terminal 1: the coordinator on :8080
 *   mvn exec:java -Dexec.mainClass=io.apicurio.registry.federation.poc.demo.DemoPeersLauncher
 * </pre>
 */
public final class DemoPeersLauncher {

    private static final int ES_PORT = 18081;
    private static final int SQL_PORT = 18082;
    private static final int SLOW_PORT = 18083;
    private static final int DOWN_PORT = 18099; // nothing listens here: models an unreachable peer

    private DemoPeersLauncher() {
    }

    public static void main(String[] args) throws Exception {
        MockPeerServer esPeer = MockPeerServer.builder()
                .structuredSearch(true)
                .agent("Translation Agent EU", "translate-eu", Visibility.PUBLIC, List.of("translate"), true)
                .agent("Billing Agent EU", "billing-eu", Visibility.PRIVATE, List.of("billing"), false)
                .build().start(ES_PORT);

        MockPeerServer sqlPeer = MockPeerServer.builder()
                .structuredSearch(false)
                .agent("Translation Agent APAC", "translate-apac", Visibility.PUBLIC, List.of("translate"), false)
                .agent("Summarizer APAC", "summarize-apac", Visibility.PUBLIC, List.of("summarize"), false)
                .build().start(SQL_PORT);

        MockPeerServer slowPeer = MockPeerServer.builder()
                .latencyMs(8000)
                .agent("Slow Agent", "slow", Visibility.PUBLIC, List.of("translate"), false)
                .build().start(SLOW_PORT);

        String downUrl = "http://127.0.0.1:" + DOWN_PORT;

        System.out.println();
        System.out.println("Mock peers started:");
        System.out.println("  ES-capable peer : " + esPeer.url());
        System.out.println("  SQL-only peer   : " + sqlPeer.url());
        System.out.println("  Slow peer       : " + slowPeer.url() + "  (8s latency -> will TIMEOUT)");
        System.out.println("  Down peer       : " + downUrl + "  (nothing listening -> UNREACHABLE)");
        System.out.println();
        System.out.println("Register them (coordinator on :8080):");
        registerCmd("es-peer", esPeer.url(), 1);
        registerCmd("sql-peer", sqlPeer.url(), 2);
        registerCmd("slow-peer", slowPeer.url(), 3);
        registerCmd("down-peer", downUrl, 4);
        System.out.println();
        System.out.println("Then run a federated search for translation agents:");
        System.out.println("  curl -s -X POST http://localhost:8080/apis/registry/v3/search/federated \\");
        System.out.println("    -H 'Content-Type: application/json' \\");
        System.out.println("    -d '{\"filters\":{\"skills\":[\"translate\"]}}' | jq");
        System.out.println();
        System.out.println("Press Ctrl+C to stop the mock peers.");

        Thread.currentThread().join();
    }

    private static void registerCmd(String name, String url, int priority) {
        System.out.println("  curl -s -X POST http://localhost:8080/apis/registry/v3/admin/peers \\");
        System.out.println("    -H 'Content-Type: application/json' \\");
        System.out.println("    -d '{\"name\":\"" + name + "\",\"url\":\"" + url
                + "\",\"priority\":" + priority + "}'");
    }
}
