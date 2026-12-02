ALTER TABLE finished_product
    DROP CHECK ck_product_status,
    ADD CONSTRAINT ck_product_receipt_status CHECK (status IN ('REGISTERED', 'IN_STOCK', 'OUTBOUND', 'QC_FAIL')),
    ALTER COLUMN status SET DEFAULT 'REGISTERED',
    ADD COLUMN inbound_detail_id BIGINT NULL,
    ADD CONSTRAINT fk_product_receipt_detail FOREIGN KEY (inbound_detail_id)
        REFERENCES inbound_detail (detail_id) ON DELETE SET NULL;
