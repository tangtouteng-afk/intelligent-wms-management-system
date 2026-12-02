CREATE TABLE pick_return_request (
    pick_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    fingerprint CHAR(64) CHARACTER SET ascii NOT NULL,
    PRIMARY KEY (pick_id, operator_id, request_id),
    CONSTRAINT fk_return_request_pick FOREIGN KEY (pick_id) REFERENCES pick_document(pick_id)
) ENGINE=InnoDB;
