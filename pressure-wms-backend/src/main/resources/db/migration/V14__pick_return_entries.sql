CREATE TABLE pick_return_entry (
    entry_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    detail_id BIGINT NOT NULL,
    quantity DECIMAL(12,2) NOT NULL,
    operator_id BIGINT,
    reason LONGTEXT NOT NULL,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pick_return_detail FOREIGN KEY (detail_id) REFERENCES pick_detail(detail_id),
    CONSTRAINT ck_pick_return_positive CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
