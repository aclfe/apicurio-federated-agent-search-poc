-- Peer registry configuration (#8573).
-- Note the deliberate absence of any credential column: a peer's credentials are stored
-- by reference (credential_secret_ref), never inline. See credential/PeerCredentialResolver
-- for why (KafkaSQL journal / gitops repo would otherwise capture the plaintext secret).
CREATE TABLE IF NOT EXISTS peer_registry (
    id VARCHAR(128) NOT NULL PRIMARY KEY,
    name VARCHAR(512) NOT NULL,
    url TEXT NOT NULL,
    enabled BOOLEAN NOT NULL,
    priority INT NOT NULL,
    credential_secret_ref VARCHAR(512),
    created_on TIMESTAMP WITHOUT TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS IDX_peer_registry_1 ON peer_registry(enabled);
CREATE UNIQUE INDEX IF NOT EXISTS IDX_peer_registry_2 ON peer_registry(url);
