-- ============================================================================
-- Pressure WMS 全表测试数据初始化脚本（幂等、按外键拓扑顺序写入）
-- 适用数据库：wms_ai（已完成 Flyway V1-V13 迁移）
-- 说明：
--   1. 保留现有 role / permission / role_permission 及首次初始化的 admin 账号。
--   2. 新增测试用户默认密码均为 123456（MD5 形式，首次登录会自动升级为 PBKDF2）。
--   3. 使用业务唯一编码 + INSERT IGNORE / 变量查询，支持重复执行不报错。
-- ============================================================================

USE wms_ai;
SET NAMES utf8mb4;

START TRANSACTION;

-- ----------------------------------------------------------------------------
-- 1. 企业与部门
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `company` (`company_code`, `company_name`, `address`, `contact_phone`)
VALUES ('COMP-PG01', '华东精密压力表制造有限公司', '上海市浦东新区精密制造园 88 号', '021-58001234');

SELECT `company_id` INTO @comp_id FROM `company` WHERE `company_code` = 'COMP-PG01' LIMIT 1;

INSERT IGNORE INTO `department` (`company_id`, `dept_code`, `dept_name`, `parent_dept_id`)
VALUES
    (@comp_id, 'DEPT-WH',   '仓储物流部', NULL),
    (@comp_id, 'DEPT-QC',   '质量检验部', NULL),
    (@comp_id, 'DEPT-PROD', '压力表装配车间', NULL),
    (@comp_id, 'DEPT-SALE', '市场销售部', NULL);

SELECT `dept_id` INTO @dept_wh_id   FROM `department` WHERE `dept_code` = 'DEPT-WH'   LIMIT 1;
SELECT `dept_id` INTO @dept_qc_id   FROM `department` WHERE `dept_code` = 'DEPT-QC'   LIMIT 1;
SELECT `dept_id` INTO @dept_prod_id FROM `department` WHERE `dept_code` = 'DEPT-PROD' LIMIT 1;
SELECT `dept_id` INTO @dept_sale_id FROM `department` WHERE `dept_code` = 'DEPT-SALE' LIMIT 1;

-- ----------------------------------------------------------------------------
-- 2. 测试用户与角色绑定（密码统一为 123456）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `user` (`username`, `password`, `real_name`, `employee_no`, `dept_id`, `phone`, `email`, `status`)
VALUES
    ('wh_keeper', 'e10adc3949ba59abbe56e057f20f883e', '张仓管', 'EMP-1001', @dept_wh_id,   '13800001001', 'keeper@wms.local', 1),
    ('qc_staff',  'e10adc3949ba59abbe56e057f20f883e', '李质检', 'EMP-1002', @dept_qc_id,   '13800001002', 'qc@wms.local',     1),
    ('sales_op',  'e10adc3949ba59abbe56e057f20f883e', '王销售', 'EMP-1003', @dept_sale_id, '13800001003', 'sales@wms.local',  1),
    ('prod_emp',  'e10adc3949ba59abbe56e057f20f883e', '赵领料', 'EMP-1004', @dept_prod_id, '13800001004', 'prod@wms.local',   1);

SELECT COALESCE(
    (SELECT `user_id` FROM `user` WHERE `username` = 'admin' LIMIT 1),
    (SELECT `user_id` FROM `user` ORDER BY `user_id` ASC LIMIT 1)
) INTO @admin_id;

SELECT `user_id` INTO @keeper_id FROM `user` WHERE `username` = 'wh_keeper' LIMIT 1;
SELECT `user_id` INTO @qc_id     FROM `user` WHERE `username` = 'qc_staff'  LIMIT 1;
SELECT `user_id` INTO @sales_id  FROM `user` WHERE `username` = 'sales_op'  LIMIT 1;
SELECT `user_id` INTO @emp_id    FROM `user` WHERE `username` = 'prod_emp'  LIMIT 1;

INSERT IGNORE INTO `user_role` (`user_id`, `role_id`)
SELECT @keeper_id, `role_id` FROM `role` WHERE `role_code` = 'storekeeper'
UNION ALL
SELECT @qc_id,     `role_id` FROM `role` WHERE `role_code` = 'qc'
UNION ALL
SELECT @sales_id,  `role_id` FROM `role` WHERE `role_code` = 'sales'
UNION ALL
SELECT @emp_id,    `role_id` FROM `role` WHERE `role_code` = 'employee';

-- ----------------------------------------------------------------------------
-- 3. 供应商、物料与扩展属性
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `supplier` (`supplier_code`, `supplier_name`, `contact_person`, `contact_phone`, `address`, `tax_id`, `bank_account`, `rating`, `status`)
VALUES
    ('SUP-001', '江南精密波登管有限公司', '陈经理', '0512-66001122', '苏州市工业园区 12 号', '91320594MA1TEST001', '6222021001000001', 5, 1),
    ('SUP-002', '东海仪表机芯配件厂',     '周经理', '0574-88003344', '宁波市北仑区 35 号',   '91330206MA2TEST002', '6222021001000002', 4, 1);

SELECT `supplier_id` INTO @sup1_id FROM `supplier` WHERE `supplier_code` = 'SUP-001' LIMIT 1;
SELECT `supplier_id` INTO @sup2_id FROM `supplier` WHERE `supplier_code` = 'SUP-002' LIMIT 1;

INSERT IGNORE INTO `material` (`material_code`, `material_name`, `category`, `specification`, `unit`, `unit_price`, `min_stock`, `max_stock`, `lead_time`, `supplier_id`, `manager_id`, `is_batch_managed`, `status`)
VALUES
    ('MAT-BDG-01', '316L不锈钢波登管',     '原材料', '0-1.6MPa C型管',   '支', 18.5000, 100.00, 2000.00, 7,  @sup1_id, @keeper_id, 1, 1),
    ('MAT-JX-01',  '黄铜精密机芯总成',     '原材料', 'Φ100 1.6级机芯',   '套', 24.0000, 80.00,  1500.00, 5,  @sup2_id, @keeper_id, 1, 1),
    ('MAT-FG-Y100','Y-100耐震压力表',      '成品',   '0-1.6MPa M20*1.5', '台', 135.0000, 20.00, 500.00,  3,  NULL,     @keeper_id, 1, 1);

SELECT `material_id` INTO @mat_bdg_id FROM `material` WHERE `material_code` = 'MAT-BDG-01'  LIMIT 1;
SELECT `material_id` INTO @mat_jx_id  FROM `material` WHERE `material_code` = 'MAT-JX-01'   LIMIT 1;
SELECT `material_id` INTO @mat_fg_id  FROM `material` WHERE `material_code` = 'MAT-FG-Y100' LIMIT 1;

INSERT IGNORE INTO `material_extension` (`ext_id`, `material_id`, `attr_key`, `attr_value`)
VALUES
    (9001, @mat_bdg_id, '材质',     'SUS316L'),
    (9002, @mat_bdg_id, '耐压上限', '2.5MPa'),
    (9003, @mat_fg_id,  '防护等级', 'IP65 充油耐震');

-- ----------------------------------------------------------------------------
-- 4. 仓库结构（库房 -> 仓库 -> 库位）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `warehouse` (`warehouse_code`, `company_id`, `warehouse_name`, `address`, `manager`, `status`)
VALUES ('WH-MAIN', @comp_id, '中心制造库房', '厂区 A 栋 1 层', '张仓管', 1);

SELECT `warehouse_id` INTO @wh_id FROM `warehouse` WHERE `warehouse_code` = 'WH-MAIN' LIMIT 1;

INSERT IGNORE INTO `storage` (`warehouse_id`, `storage_code`, `storage_name`, `storage_type`, `status`)
VALUES
    (@wh_id, 'ST-RAW', '原材料仓', '原材料仓', 1),
    (@wh_id, 'ST-FG',  '成品仓',   '成品仓',   1);

SELECT `storage_id` INTO @st_raw_id FROM `storage` WHERE `warehouse_id` = @wh_id AND `storage_code` = 'ST-RAW' LIMIT 1;
SELECT `storage_id` INTO @st_fg_id  FROM `storage` WHERE `warehouse_id` = @wh_id AND `storage_code` = 'ST-FG'  LIMIT 1;

INSERT IGNORE INTO `location` (`storage_id`, `location_code`, `location_name`, `is_occupied`, `status`)
VALUES
    (@st_raw_id, 'A-01-01', '原料A区1排1位', 1, 1),
    (@st_raw_id, 'A-01-02', '原料A区1排2位', 1, 1),
    (@st_fg_id,  'F-01-01', '成品F区1排1位', 1, 1);

SELECT `location_id` INTO @loc_raw1_id FROM `location` WHERE `storage_id` = @st_raw_id AND `location_code` = 'A-01-01' LIMIT 1;
SELECT `location_id` INTO @loc_raw2_id FROM `location` WHERE `storage_id` = @st_raw_id AND `location_code` = 'A-01-02' LIMIT 1;
SELECT `location_id` INTO @loc_fg1_id  FROM `location` WHERE `storage_id` = @st_fg_id  AND `location_code` = 'F-01-01' LIMIT 1;

-- ----------------------------------------------------------------------------
-- 5. 采购订单与明细
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `purchase_order` (`po_no`, `supplier_id`, `erp_po_no`, `order_date`, `expected_delivery_date`, `total_amount`, `status`, `sync_status`, `created_by`)
VALUES ('PO20261201001', @sup1_id, 'ERP-PO-8801', '2026-12-01', '2026-12-05', 4250.0000, 'RECEIVED', 'SYNCED', @admin_id);

SELECT `po_id` INTO @po_id FROM `purchase_order` WHERE `po_no` = 'PO20261201001' LIMIT 1;

INSERT IGNORE INTO `purchase_order_detail` (`detail_id`, `po_id`, `material_id`, `quantity`, `received_quantity`, `inbound_quantity`, `unit_price`, `amount`, `expected_delivery_date`, `status`)
VALUES
    (9101, @po_id, @mat_bdg_id, 100.00, 100.00, 100.00, 18.5000, 1850.0000, '2026-12-05', 'COMPLETED'),
    (9102, @po_id, @mat_jx_id,  100.00, 100.00, 100.00, 24.0000, 2400.0000, '2026-12-05', 'COMPLETED');

-- ----------------------------------------------------------------------------
-- 6. 入库单、入库明细与来料质检
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `inbound_document` (`inbound_no`, `inbound_type`, `po_id`, `storage_id`, `operator_id`, `inbound_date`, `total_quantity`, `status`, `sync_status`, `remark`)
VALUES
    ('INB20261201001', 'PURCHASE',   @po_id, @st_raw_id, @keeper_id, '2026-12-01 09:30:00', 200.00, 'STORED', 'SYNCED', '采购原料入库'),
    ('INB20261201002', 'PRODUCTION', NULL,   @st_fg_id,  @keeper_id, '2026-12-01 14:00:00', 2.00,   'STORED', 'SYNCED', '成品装配完工入库');

SELECT `inbound_id` INTO @inb_raw_id FROM `inbound_document` WHERE `inbound_no` = 'INB20261201001' LIMIT 1;
SELECT `inbound_id` INTO @inb_fg_id  FROM `inbound_document` WHERE `inbound_no` = 'INB20261201002' LIMIT 1;

INSERT IGNORE INTO `inbound_detail` (`detail_id`, `inbound_id`, `po_detail_id`, `material_id`, `location_id`, `batch_no`, `quantity`, `unit_price`, `total_amount`, `qc_result`)
VALUES
    (9201, @inb_raw_id, 9101, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 100.00, 18.5000,  1850.0000, 'PASS'),
    (9202, @inb_raw_id, 9102, @mat_jx_id,  @loc_raw2_id, 'B-RAW-261201', 100.00, 24.0000,  2400.0000, 'PASS'),
    (9203, @inb_fg_id,  NULL, @mat_fg_id,  @loc_fg1_id,  'B-FG-261201',  2.00,   135.0000, 270.0000,  'PASS');

INSERT IGNORE INTO `qc_record` (`inbound_detail_id`, `qc_no`, `qc_type`, `qc_staff_id`, `sample_quantity`, `defect_quantity`, `defect_description`, `qc_result`, `qc_date`)
VALUES
    (9201, 'QC20261201001', 'INCOMING', @qc_id, 10.00, 0.00, '外观及耐压抽检合格', 'PASS', '2026-12-01 09:45:00'),
    (9202, 'QC20261201002', 'INCOMING', @qc_id, 10.00, 0.00, '机芯齿轮啮合顺畅',   'PASS', '2026-12-01 09:50:00');

-- ----------------------------------------------------------------------------
-- 7. 实时库存、库存流水与预警配置
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `inventory` (`material_id`, `location_id`, `batch_no`, `quantity`, `locked_quantity`, `last_inbound_time`, `last_outbound_time`)
VALUES
    (@mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 80.00, 0.00, '2026-12-01 09:55:00', '2026-12-01 11:00:00'),
    (@mat_jx_id,  @loc_raw2_id, 'B-RAW-261201', 90.00, 0.00, '2026-12-01 09:55:00', NULL),
    (@mat_fg_id,  @loc_fg1_id,  'B-FG-261201',  1.00,  0.00, '2026-12-01 14:10:00', '2026-12-01 16:00:00');

INSERT IGNORE INTO `inventory_transaction` (`transaction_id`, `material_id`, `location_id`, `batch_no`, `transaction_type`, `quantity`, `before_quantity`, `after_quantity`, `reference_type`, `reference_id`, `operator_id`, `transaction_time`, `remark`)
VALUES
    (9301, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 'IN',  100.00, 0.00,   100.00, 'INBOUND',  @inb_raw_id, @keeper_id, '2026-12-01 09:55:00', '采购入库上架'),
    (9302, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 'OUT', -20.00, 100.00, 80.00,  'PICK',     9401,        @keeper_id, '2026-12-01 11:00:00', '生产领料出库'),
    (9303, @mat_fg_id,  @loc_fg1_id,  'B-FG-261201',  'IN',  2.00,   0.00,   2.00,   'INBOUND',  @inb_fg_id,  @keeper_id, '2026-12-01 14:10:00', '成品完工入库'),
    (9304, @mat_fg_id,  @loc_fg1_id,  'B-FG-261201',  'OUT', -1.00,  2.00,   1.00,   'OUTBOUND', 9501,        @keeper_id, '2026-12-01 16:00:00', '销售出库扣减');

INSERT IGNORE INTO `inventory_warning_config` (`material_id`, `min_threshold`, `max_threshold`, `warn_type`, `notify_roles`, `is_enabled`)
VALUES
    (@mat_bdg_id, 100.00, 2000.00, 'BOTH', 'admin,storekeeper', 1),
    (@mat_fg_id,  20.00,  500.00,  'LOW',  'admin,storekeeper', 1);

-- ----------------------------------------------------------------------------
-- 8. 领料申请、领料单与明细
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `pick_application` (`application_no`, `material_id`, `work_order_no`, `prod_work_order_no`, `applicant_id`, `dept_id`, `approver_id`, `approved_by`, `approved_time`, `expected_pick_date`, `requested_quantity`, `status`, `remark`)
VALUES ('PA20261201001', @mat_bdg_id, '316L不锈钢波登管', 'WO-20261201-01', @emp_id, @dept_prod_id, @keeper_id, @keeper_id, '2026-12-01 10:15:00', '2026-12-01', 20.00, 'COMPLETED', 'Y-100 压力表装配领料');

SELECT `application_id` INTO @pick_app_id FROM `pick_application` WHERE `application_no` = 'PA20261201001' LIMIT 1;

INSERT IGNORE INTO `pick_document` (`pick_id`, `pick_no`, `application_id`, `storage_id`, `operator_id`, `pick_date`, `total_quantity`, `status`, `sync_status`, `signed_by`, `signed_time`, `remark`)
VALUES (9401, 'PK20261201001', @pick_app_id, @st_raw_id, @keeper_id, '2026-12-01 10:30:00', 20.00, 'COMPLETED', 'SYNCED', '赵领料', '2026-12-01 11:00:00', '已完成发料签收');

INSERT IGNORE INTO `pick_detail` (`detail_id`, `pick_id`, `material_id`, `location_id`, `batch_no`, `planned_quantity`, `actual_quantity`, `returned_quantity`, `check_status`, `check_remark`)
VALUES (9411, 9401, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 20.00, 20.00, 0.00, 'PASS', '核对批次数量无误');

-- ----------------------------------------------------------------------------
-- 9. 出库单、出库明细、领料出库唯一凭证
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `outbound_document` (`outbound_id`, `outbound_no`, `outbound_type`, `pick_id`, `sales_order_no`, `customer_name`, `storage_id`, `operator_id`, `outbound_date`, `total_quantity`, `status`, `sync_status`, `remark`)
VALUES
    (9501, 'OUT20261201001', 'SALE', NULL, 'SO-20261201-08', '上海石化设备工程公司', @st_fg_id,  @sales_id,  '2026-12-01 16:00:00', 1.00,  'COMPLETED', 'SYNCED', '成品销售出库'),
    (9502, 'OUT20261201002', 'PICK', 9401, NULL,             NULL,                   @st_raw_id, @keeper_id, '2026-12-01 11:05:00', 20.00, 'COMPLETED', 'SYNCED', '领料单关联出库确认');

INSERT IGNORE INTO `outbound_detail` (`detail_id`, `outbound_id`, `material_id`, `location_id`, `batch_no`, `quantity`, `unit_price`, `total_amount`)
VALUES
    (9511, 9501, @mat_fg_id,  @loc_fg1_id,  'B-FG-261201',  1.00,  135.0000, 135.0000),
    (9512, 9502, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 20.00, 18.5000,  370.0000);

INSERT IGNORE INTO `outbound_pick_receipt` (`pick_id`, `outbound_id`)
VALUES (9401, 9502);

-- ----------------------------------------------------------------------------
-- 10. 成品档案、成品出库关联、成品入库单、成品校验记录
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `finished_product` (`product_id`, `material_id`, `serial_no`, `thread_spec`, `range_min`, `range_max`, `accuracy_class`, `production_batch_no`, `production_date`, `qc_result`, `qc_date`, `qc_staff_id`, `status`, `inbound_detail_id`)
VALUES
    (9601, @mat_fg_id, 'PG-Y100-20261201-001', 'M20*1.5', 0.000, 1.600, 1.6, 'B-FG-261201', '2026-12-01', 'PASS', '2026-12-01 13:50:00', @qc_id, 'OUTBOUND', 9203),
    (9602, @mat_fg_id, 'PG-Y100-20261201-002', 'M20*1.5', 0.000, 1.600, 1.6, 'B-FG-261201', '2026-12-01', 'PASS', '2026-12-01 13:55:00', @qc_id, 'IN_STOCK', 9203);

INSERT IGNORE INTO `outbound_detail_product` (`outbound_id`, `outbound_detail_id`, `product_id`, `serial_no`)
VALUES (9501, 9511, 9601, 'PG-Y100-20261201-001');

INSERT IGNORE INTO `product_inbound` (`inbound_id`, `inbound_no`, `work_order_no`, `storage_id`, `operator_id`, `inbound_date`, `total_quantity`, `status`, `sync_status`)
VALUES (9611, 'PINB20261201001', 'WO-20261201-01', @st_fg_id, @keeper_id, '2026-12-01 14:00:00', 2, 'COMPLETED', 'SYNCED');

INSERT IGNORE INTO `product_qc_record` (`product_id`, `inbound_id`, `qc_no`, `equipment_id`, `pressure_value`, `temperature`, `humidity`, `deviation`, `qc_result`, `qc_date`, `qc_staff_id`, `raw_data`)
VALUES
    (9601, 9611, 'PQC20261201001', 'CAL-BENCH-01', 1.600, 23.50, 48.00, 0.008, 'PASS', '2026-12-01 13:50:00', @qc_id, '{"points":[0.0,0.4,0.8,1.2,1.6],"maxError":0.008}'),
    (9602, 9611, 'PQC20261201002', 'CAL-BENCH-01', 1.600, 23.50, 48.00, 0.010, 'PASS', '2026-12-01 13:55:00', @qc_id, '{"points":[0.0,0.4,0.8,1.2,1.6],"maxError":0.010}');

-- ----------------------------------------------------------------------------
-- 11. 库存盘点与盘点明细
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `inventory_count` (`count_id`, `count_no`, `count_type`, `storage_id`, `operator_id`, `counter_id`, `count_date`, `status`, `total_items`, `diff_items`, `remark`)
VALUES (9701, 'CNT20261201001', 'CYCLE', @st_raw_id, @keeper_id, @admin_id, '2026-12-01', 'COMPLETED', 2, 0, '原材料仓日常循环盘点，账实相符');

INSERT IGNORE INTO `count_detail` (`detail_id`, `count_id`, `material_id`, `location_id`, `batch_no`, `system_quantity`, `actual_quantity`, `diff_quantity`, `diff_reason`, `review_status`)
VALUES
    (9711, 9701, @mat_bdg_id, @loc_raw1_id, 'B-RAW-261201', 80.00, 80.00, 0.00, NULL, 'PASS'),
    (9712, 9701, @mat_jx_id,  @loc_raw2_id, 'B-RAW-261201', 90.00, 90.00, 0.00, NULL, 'PASS');

-- ----------------------------------------------------------------------------
-- 12. 质量追溯链与批次关系
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `traceability_chain` (`trace_id`, `product_id`, `trace_no`, `batch_no`, `raw_material_batch`, `supplier_id`, `inbound_doc_no`, `pick_doc_no`, `work_order_no`, `qc_record_no`, `outbound_doc_no`, `customer_name`, `trace_data`)
VALUES
    (9801, 9601, 'TRC20261201001', 'B-FG-261201', 'B-RAW-261201', @sup1_id, 'INB20261201001', 'PK20261201001', 'WO-20261201-01', 'PQC20261201001', 'OUT20261201001', '上海石化设备工程公司', '{"stage":"OUTBOUND","verified":true}');

INSERT IGNORE INTO `batch_relationship` (`relation_id`, `parent_batch_no`, `child_batch_no`, `material_id`, `relation_type`, `quantity`)
VALUES (9811, 'B-FG-261201', 'B-RAW-261201', @mat_bdg_id, 'PRODUCTION', 20.00);

-- ----------------------------------------------------------------------------
-- 13. ERP / MES 同步日志
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `erp_sync_log` (`log_id`, `sync_type`, `sync_direction`, `reference_no`, `request_data`, `response_data`, `sync_status`, `error_message`, `retry_count`, `operator_id`)
VALUES (9901, 'PURCHASE_ORDER', 'IN', 'PO20261201001', '{"poNo":"PO20261201001"}', '{"code":200,"msg":"ok"}', 'SUCCESS', NULL, 0, @admin_id);

INSERT IGNORE INTO `mes_sync_log` (`log_id`, `sync_type`, `sync_direction`, `reference_no`, `request_data`, `response_data`, `sync_status`, `error_message`, `retry_count`, `operator_id`)
VALUES (9911, 'PICK_FEEDBACK', 'OUT', 'PK20261201001', '{"pickNo":"PK20261201001"}', '{"code":200,"msg":"received"}', 'SUCCESS', NULL, 0, @keeper_id);

-- ----------------------------------------------------------------------------
-- 14. 阶段2 AI 模块表（人脸特征、RAG 知识库/分块/会话、知识图谱同步队列）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO `face_feature` (`id`, `user_id`, `feature`, `note`)
VALUES (9921, @admin_id, '0.125,0.250,-0.125,0.500', '测试占位特征向量（实际登录请通过人脸录入页面采集）');

INSERT IGNORE INTO `rag_document` (`id`, `owner_user_id`, `filename`, `file_type`, `file_size`, `content`, `text_content`, `chunk_count`, `status`, `error_msg`, `note`)
VALUES (
    9931,
    @admin_id,
    '压力表检验与仓储规范.md',
    'md',
    256,
    CAST('# 压力表检验规范\nY-100 耐震压力表精度等级为 1.6 级，出库前须完成 0-1.6MPa 多点校验并记录序列号。\n原材料 316L 波登管安全库存下限为 100 支。' AS BINARY),
    '# 压力表检验规范\nY-100 耐震压力表精度等级为 1.6 级，出库前须完成 0-1.6MPa 多点校验并记录序列号。\n原材料 316L 波登管安全库存下限为 100 支。',
    1,
    'READY',
    '',
    '系统初始化测试文档'
);

INSERT IGNORE INTO `rag_chunk` (`id`, `doc_id`, `owner_user_id`, `chunk_index`, `content`, `embedding`)
VALUES (
    9941,
    9931,
    @admin_id,
    0,
    'Y-100 耐震压力表精度等级为 1.6 级，出库前须完成 0-1.6MPa 多点校验并记录序列号。原材料 316L 波登管安全库存下限为 100 支。',
    '0.1000,0.2000,0.3000,0.4000'
);

INSERT IGNORE INTO `rag_chat_message` (`id`, `owner_user_id`, `session_id`, `role`, `content`, `sources`)
VALUES
    (9951, @admin_id, 'seed-session-001', 'user',      'Y-100 耐震压力表的精度等级是多少？', NULL),
    (9952, @admin_id, 'seed-session-001', 'assistant', 'Y-100 耐震压力表的精度等级为 1.6 级，出库前须完成 0-1.6MPa 多点校验并记录序列号 [1]。', '[{"docId":9931,"filename":"压力表检验与仓储规范.md","chunkIndex":0,"score":0.92}]');

INSERT IGNORE INTO `kg_sync_job` (`owner_user_id`, `document_id`, `requested_version`, `synced_version`, `attempts`, `synced_at`, `last_error`)
VALUES (@admin_id, 9931, 1, 1, 0, NOW(), '');

COMMIT;
