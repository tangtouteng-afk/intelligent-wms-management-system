CREATE TABLE outbound_pick_receipt (
    pick_id BIGINT NOT NULL PRIMARY KEY,
    outbound_id BIGINT NOT NULL UNIQUE,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pick_receipt_source FOREIGN KEY(pick_id) REFERENCES pick_document(pick_id),
    CONSTRAINT fk_pick_receipt_outbound FOREIGN KEY(outbound_id) REFERENCES outbound_document(outbound_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='领料实发的出库凭证，每个来源仅能确认一次';
-- Preserve existing history, while preventing any further reuse of already referenced sources.
INSERT INTO outbound_pick_receipt(pick_id,outbound_id)
SELECT pick_id,MIN(outbound_id) FROM outbound_document WHERE pick_id IS NOT NULL AND status='COMPLETED' GROUP BY pick_id;
