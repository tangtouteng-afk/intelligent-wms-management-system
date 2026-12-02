-- 核心业务闭环改造增量迁移脚本（第 1-4 项）
-- 请在目标 WMS 数据库中执行（如列已存在可跳过对应 ALTER 语句）

-- 1. 采购明细增加已入库数量字段
ALTER TABLE purchase_order_detail
    ADD COLUMN inbound_quantity DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '已入库数量' AFTER received_quantity;

-- 2. 入库明细增加来源采购明细ID字段
ALTER TABLE inbound_detail
    ADD COLUMN po_detail_id BIGINT NULL COMMENT '来源采购明细ID' AFTER inbound_id;

-- 3. 领料明细增加已退料数量字段
ALTER TABLE pick_detail
    ADD COLUMN returned_quantity DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '已退料数量' AFTER actual_quantity;

-- 4. 新增出库明细与成品序列号关联表
CREATE TABLE IF NOT EXISTS outbound_detail_product (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    outbound_id        BIGINT       NOT NULL COMMENT '出库单ID',
    outbound_detail_id BIGINT       NOT NULL COMMENT '出库明细ID',
    product_id         BIGINT       NOT NULL COMMENT '成品ID',
    serial_no          VARCHAR(64)  NOT NULL COMMENT '成品序列号',
    created_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_outbound_product (product_id),
    KEY idx_outbound_detail_id (outbound_detail_id),
    KEY idx_outbound_id (outbound_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出库明细与成品序列号关联表';
