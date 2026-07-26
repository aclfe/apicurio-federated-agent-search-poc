package io.apicurio.registry.federation.poc.peer;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQL-backed CRUD for peer registry configuration (#8573).
 *
 * <p>Modelled on the registry's {@code RegistryStorage} DAO pattern (plain JDBC over the Agroal
 * datasource). The real feature would implement the same operations across all four storage
 * variants; this POC realises the canonical SQL variant and documents the cross-variant
 * requirement in the README.
 */
@ApplicationScoped
public class PeerRegistryStore {

    @Inject
    DataSource dataSource;

    public PeerRegistry create(PeerRegistry peer) {
        String sql = "INSERT INTO peer_registry "
                + "(id, name, url, enabled, priority, credential_secret_ref, created_on) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, peer.getId());
            ps.setString(2, peer.getName());
            ps.setString(3, peer.getUrl());
            ps.setBoolean(4, peer.isEnabled());
            ps.setInt(5, peer.getPriority());
            ps.setString(6, peer.getCredentialSecretRef());
            ps.setTimestamp(7, Timestamp.from(peer.getCreatedOn()));
            ps.executeUpdate();
            return peer;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create peer registry", e);
        }
    }

    public Optional<PeerRegistry> get(String id) {
        String sql = "SELECT * FROM peer_registry WHERE id = ?";
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load peer registry", e);
        }
    }

    public List<PeerRegistry> list() {
        return query("SELECT * FROM peer_registry ORDER BY priority ASC, created_on ASC");
    }

    public List<PeerRegistry> listEnabled() {
        return query("SELECT * FROM peer_registry WHERE enabled = TRUE ORDER BY priority ASC, created_on ASC");
    }

    public boolean update(PeerRegistry peer) {
        String sql = "UPDATE peer_registry SET name = ?, url = ?, enabled = ?, priority = ?, "
                + "credential_secret_ref = ? WHERE id = ?";
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, peer.getName());
            ps.setString(2, peer.getUrl());
            ps.setBoolean(3, peer.isEnabled());
            ps.setInt(4, peer.getPriority());
            ps.setString(5, peer.getCredentialSecretRef());
            ps.setString(6, peer.getId());
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update peer registry", e);
        }
    }

    public boolean delete(String id) {
        try (Connection c = dataSource.getConnection();
                PreparedStatement ps = c.prepareStatement("DELETE FROM peer_registry WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete peer registry", e);
        }
    }

    private List<PeerRegistry> query(String sql) {
        List<PeerRegistry> peers = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
                PreparedStatement ps = c.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                peers.add(map(rs));
            }
            return peers;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to list peer registries", e);
        }
    }

    private PeerRegistry map(ResultSet rs) throws SQLException {
        Timestamp created = rs.getTimestamp("created_on");
        return PeerRegistry.builder()
                .id(rs.getString("id"))
                .name(rs.getString("name"))
                .url(rs.getString("url"))
                .enabled(rs.getBoolean("enabled"))
                .priority(rs.getInt("priority"))
                .credentialSecretRef(rs.getString("credential_secret_ref"))
                .createdOn(created != null ? created.toInstant() : Instant.now())
                .build();
    }
}
