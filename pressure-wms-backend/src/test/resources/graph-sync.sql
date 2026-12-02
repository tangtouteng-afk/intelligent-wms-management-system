CREATE TABLE IF NOT EXISTS kg_sync_job (
    owner_user_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    requested_version BIGINT NOT NULL DEFAULT 1,
    synced_version BIGINT NOT NULL DEFAULT 0,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    synced_at TIMESTAMP NULL,
    last_error VARCHAR(200) NOT NULL DEFAULT '',
    PRIMARY KEY (owner_user_id, document_id),
    KEY idx_kg_sync_due (next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
