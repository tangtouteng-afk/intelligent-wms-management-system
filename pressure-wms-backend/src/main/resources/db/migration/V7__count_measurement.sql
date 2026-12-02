ALTER TABLE inventory_count DROP CHECK ck_count_status,
    ADD CONSTRAINT ck_count_lifecycle CHECK (status IN ('CREATED','COUNTING','REVIEW','COMPLETED','CANCELLED'));
ALTER TABLE count_detail MODIFY actual_quantity DECIMAL(12,2) NULL COMMENT '实盘数，NULL 表示尚未确认';
-- Open legacy rows initialized to 0/0 are indistinguishable from an unrecorded measurement.
UPDATE count_detail d JOIN inventory_count c ON c.count_id = d.count_id
SET d.actual_quantity = NULL, d.diff_quantity = NULL
WHERE c.status IN ('CREATED','COUNTING') AND d.review_status = 'PENDING'
  AND d.actual_quantity = 0 AND d.diff_quantity = 0;
