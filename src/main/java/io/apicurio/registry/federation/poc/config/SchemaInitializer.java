package io.apicurio.registry.federation.poc.config;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.stream.Collectors;

/**
 * Applies the peer-registry DDL at startup. The real feature would ship this as an
 * {@code app/src/main/resources/io/apicurio/registry/storage/impl/sql/upgrades/} migration with a
 * {@code DB_VERSION} bump; the POC applies it directly to keep the slice self-contained.
 */
@ApplicationScoped
public class SchemaInitializer {

    private static final Logger log = Logger.getLogger(SchemaInitializer.class);

    @Inject
    DataSource dataSource;

    void onStart(@Observes StartupEvent event) {
        String ddl = readDdl();
        String cleaned = ddl.lines().filter(line -> !line.strip().startsWith("--"))
                .collect(Collectors.joining("\n"));
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String raw : cleaned.split(";")) {
                String sql = raw.strip();
                if (!sql.isEmpty()) {
                    statement.execute(sql);
                }
            }
            log.info("Peer registry schema initialized");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize peer registry schema", e);
        }
    }

    private String readDdl() {
        try (InputStream in = getClass().getResourceAsStream("/db/peers.ddl")) {
            if (in == null) {
                throw new IllegalStateException("db/peers.ddl not found on classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to read db/peers.ddl", e);
        }
    }
}
