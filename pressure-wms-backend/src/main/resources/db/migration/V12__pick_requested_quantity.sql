ALTER TABLE pick_application ADD COLUMN requested_quantity DECIMAL(12,2) NULL COMMENT '申请数量，旧单据未知值保留NULL',
    ADD CONSTRAINT ck_pick_requested_qty CHECK(requested_quantity IS NULL OR requested_quantity > 0);
