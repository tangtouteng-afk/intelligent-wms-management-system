-- ============================================================
-- 数据库：wms（仓库管理系统）
-- 字符集：utf8mb4
-- ============================================================

-- ============================================================
-- 模块一：基础数据模块（9张表）
-- ============================================================

-- 1. 企业表
DROP TABLE IF EXISTS `company`;
CREATE TABLE `company` (
    `company_id`      BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '企业ID',
    `company_code`    VARCHAR(20)   NOT NULL COMMENT '企业编码',
    `company_name`    VARCHAR(100)  NOT NULL COMMENT '企业名称',
    `address`         VARCHAR(200)  DEFAULT NULL COMMENT '地址',
    `contact_phone`   VARCHAR(20)   DEFAULT NULL COMMENT '联系电话',
    `created_time`    DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`    DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`company_id`),
    UNIQUE KEY `uk_company_code` (`company_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='企业表';


-- 2. 部门表
DROP TABLE IF EXISTS `department`;
CREATE TABLE `department` (
    `dept_id`         BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '部门ID',
    `company_id`      BIGINT(20)    NOT NULL COMMENT '所属企业ID',
    `dept_code`       VARCHAR(20)   NOT NULL COMMENT '部门编码',
    `dept_name`       VARCHAR(50)   NOT NULL COMMENT '部门名称',
    `parent_dept_id`  BIGINT(20)    DEFAULT NULL COMMENT '上级部门ID',
    `created_time`    DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`dept_id`),
    UNIQUE KEY `uk_dept_code` (`dept_code`),
    CONSTRAINT `fk_dept_company` FOREIGN KEY (`company_id`) REFERENCES `company` (`company_id`),
    CONSTRAINT `fk_dept_parent` FOREIGN KEY (`parent_dept_id`) REFERENCES `department` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门表';


-- 3. 用户表
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user` (
    `user_id`          BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username`         VARCHAR(50)   NOT NULL COMMENT '用户名',
    `password`         VARCHAR(255)  NOT NULL COMMENT '密码',
    `real_name`        VARCHAR(50)   NOT NULL COMMENT '真实姓名',
    `employee_no`      VARCHAR(20)   NOT NULL COMMENT '工号',
    `dept_id`          BIGINT(20)    NOT NULL COMMENT '所属部门ID',
    `phone`            VARCHAR(20)   DEFAULT NULL COMMENT '手机号',
    `email`            VARCHAR(100)  DEFAULT NULL COMMENT '邮箱',
    `status`           TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：0-禁用，1-启用',
    `last_login_time`  DATETIME      DEFAULT NULL COMMENT '最后登录时间',
    `created_time`     DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`     DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`user_id`),
    UNIQUE KEY `uk_user_username` (`username`),
    UNIQUE KEY `uk_user_employee_no` (`employee_no`),
    CONSTRAINT `fk_user_dept` FOREIGN KEY (`dept_id`) REFERENCES `department` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';


-- 4. 角色表
DROP TABLE IF EXISTS `role`;
CREATE TABLE `role` (
    `role_id`      BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '角色ID',
    `role_code`    VARCHAR(30)   NOT NULL COMMENT '角色编码',
    `role_name`    VARCHAR(50)   NOT NULL COMMENT '角色名称',
    `description`  VARCHAR(200)  DEFAULT NULL COMMENT '角色描述',
    `created_time` DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`role_id`),
    UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';


-- 5. 用户角色关联表
DROP TABLE IF EXISTS `user_role`;
CREATE TABLE `user_role` (
    `id`           BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    `user_id`      BIGINT(20) NOT NULL COMMENT '用户ID',
    `role_id`      BIGINT(20) NOT NULL COMMENT '角色ID',
    `created_time` DATETIME   NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_role` (`user_id`, `role_id`),
    CONSTRAINT `fk_userrole_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `fk_userrole_role` FOREIGN KEY (`role_id`) REFERENCES `role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联表';


-- 6. 权限表
DROP TABLE IF EXISTS `permission`;
CREATE TABLE `permission` (
    `perm_id`        BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '权限ID',
    `perm_code`      VARCHAR(50)   NOT NULL COMMENT '权限编码',
    `perm_name`      VARCHAR(50)   NOT NULL COMMENT '权限名称',
    `resource_type`  VARCHAR(20)   NOT NULL COMMENT '资源类型：menu/button/api',
    `resource_url`   VARCHAR(200)  DEFAULT NULL COMMENT '资源路径',
    `parent_perm_id` BIGINT(20)    DEFAULT NULL COMMENT '上级权限ID',
    `created_time`   DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`perm_id`),
    UNIQUE KEY `uk_perm_code` (`perm_code`),
    CONSTRAINT `fk_perm_parent` FOREIGN KEY (`parent_perm_id`) REFERENCES `permission` (`perm_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限表';


-- 7. 角色权限关联表
DROP TABLE IF EXISTS `role_permission`;
CREATE TABLE `role_permission` (
    `id`           BIGINT(20) NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    `role_id`      BIGINT(20) NOT NULL COMMENT '角色ID',
    `perm_id`      BIGINT(20) NOT NULL COMMENT '权限ID',
    `created_time` DATETIME   NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_perm` (`role_id`, `perm_id`),
    CONSTRAINT `fk_roleperm_role` FOREIGN KEY (`role_id`) REFERENCES `role` (`role_id`),
    CONSTRAINT `fk_roleperm_perm` FOREIGN KEY (`perm_id`) REFERENCES `permission` (`perm_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色权限关联表';

-- ============================================================
-- 供应商表（模块三：采购模块）
-- ============================================================
DROP TABLE IF EXISTS `supplier`;
CREATE TABLE `supplier` (
    `supplier_id`     BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '供应商ID',
    `supplier_code`   VARCHAR(20)   NOT NULL COMMENT '供应商编码',
    `supplier_name`   VARCHAR(100)  NOT NULL COMMENT '供应商名称',
    `contact_person`  VARCHAR(50)   DEFAULT NULL COMMENT '联系人',
    `contact_phone`   VARCHAR(20)   DEFAULT NULL COMMENT '联系电话',
    `address`         VARCHAR(200)  DEFAULT NULL COMMENT '地址',
    `tax_id`          VARCHAR(50)   DEFAULT NULL COMMENT '税号',
    `bank_account`    VARCHAR(50)   DEFAULT NULL COMMENT '银行账号',
    `rating`          TINYINT(1)    DEFAULT NULL COMMENT '评级：1-5星',
    `status`          TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `created_time`    DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`    DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`supplier_id`),
    UNIQUE KEY `uk_supplier_code` (`supplier_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='供应商表';

-- 8. 物料表
DROP TABLE IF EXISTS `material`;
CREATE TABLE `material` (
    `material_id`     BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '物料ID',
    `material_code`   VARCHAR(30)    NOT NULL COMMENT '物料编码',
    `material_name`   VARCHAR(100)   NOT NULL COMMENT '物料名称',
    `category`        VARCHAR(30)    NOT NULL COMMENT '物料类别',
    `specification`   VARCHAR(100)   DEFAULT NULL COMMENT '规格型号',
    `unit`            VARCHAR(10)    NOT NULL COMMENT '计量单位',
    `unit_price`      DECIMAL(12,4)  DEFAULT NULL COMMENT '单价',
    `min_stock`       DECIMAL(12,2)  DEFAULT NULL COMMENT '最低库存预警值',
    `max_stock`       DECIMAL(12,2)  DEFAULT NULL COMMENT '最高库存预警值',
    `lead_time`       INT(11)        DEFAULT NULL COMMENT '采购提前期（天）',
    `supplier_id`     BIGINT(20)     DEFAULT NULL COMMENT '默认供应商ID',
    `manager_id`      BIGINT(20)     DEFAULT NULL COMMENT '分管仓库管理员ID',
    `is_batch_managed` TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否批次管理：1-是，0-否',
    `status`          TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `created_time`    DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`    DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`material_id`),
    UNIQUE KEY `uk_material_code` (`material_code`),
    CONSTRAINT `fk_material_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`supplier_id`),
    CONSTRAINT `fk_material_manager` FOREIGN KEY (`manager_id`) REFERENCES `user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物料表';


-- 9. 物料扩展属性表
DROP TABLE IF EXISTS `material_extension`;
CREATE TABLE `material_extension` (
    `ext_id`       BIGINT(20)   NOT NULL AUTO_INCREMENT COMMENT '扩展属性ID',
    `material_id`  BIGINT(20)   NOT NULL COMMENT '物料ID',
    `attr_key`     VARCHAR(30)  NOT NULL COMMENT '属性键',
    `attr_value`   VARCHAR(100) NOT NULL COMMENT '属性值',
    `created_time` DATETIME     NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`ext_id`),
    CONSTRAINT `fk_materext_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物料扩展属性表';

-- ============================================================
-- 模块二：仓库结构模块
-- ============================================================

-- 10. 库房表
DROP TABLE IF EXISTS `warehouse`;
CREATE TABLE `warehouse` (
    `warehouse_id`   BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '库房ID',
    `company_id`     BIGINT(20)    NOT NULL COMMENT '所属企业ID',
    `warehouse_code` VARCHAR(20)   NOT NULL COMMENT '库房编码',
    `warehouse_name` VARCHAR(50)   NOT NULL COMMENT '库房名称',
    `address`        VARCHAR(200)  DEFAULT NULL COMMENT '库房地址',
    `manager`        VARCHAR(50)   DEFAULT NULL COMMENT '负责人',
    `status`         TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `created_time`   DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`warehouse_id`),
    UNIQUE KEY `uk_warehouse_code` (`warehouse_code`),
    CONSTRAINT `fk_warehouse_company` FOREIGN KEY (`company_id`) REFERENCES `company` (`company_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库房表';


-- 11. 仓库表
DROP TABLE IF EXISTS `storage`;
CREATE TABLE `storage` (
    `storage_id`   BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '仓库ID',
    `warehouse_id` BIGINT(20)    NOT NULL COMMENT '所属库房ID',
    `storage_code` VARCHAR(20)   NOT NULL COMMENT '仓库编码',
    `storage_name` VARCHAR(50)   NOT NULL COMMENT '仓库名称',
    `storage_type` VARCHAR(20)   NOT NULL COMMENT '仓库类型：原材料仓/半成品仓/成品仓/待检区/不良品区',
    `status`       TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `created_time` DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`storage_id`),
    UNIQUE KEY `uk_storage_wh_code` (`warehouse_id`, `storage_code`),
    CONSTRAINT `fk_storage_warehouse` FOREIGN KEY (`warehouse_id`) REFERENCES `warehouse` (`warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库表';


-- 12. 库位表
DROP TABLE IF EXISTS `location`;
CREATE TABLE `location` (
    `location_id`   BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '库位ID',
    `storage_id`    BIGINT(20)    NOT NULL COMMENT '所属仓库ID',
    `location_code` VARCHAR(20)   NOT NULL COMMENT '库位编码',
    `location_name` VARCHAR(50)   NOT NULL COMMENT '库位名称',
    `is_occupied`   TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否占用：0-空，1-占用',
    `status`        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `created_time`  DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`location_id`),
    UNIQUE KEY `uk_location_storage_code` (`storage_id`, `location_code`),
    CONSTRAINT `fk_location_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库位表';

-- ============================================================
-- 模块三：采购模块（剩余2张表）
-- ============================================================

-- 14. 采购订单表
DROP TABLE IF EXISTS `purchase_order`;
CREATE TABLE `purchase_order` (
    `po_id`                BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '采购订单ID',
    `po_no`                VARCHAR(30)    NOT NULL COMMENT '采购订单编号',
    `supplier_id`          BIGINT(20)     NOT NULL COMMENT '供应商ID',
    `erp_po_no`            VARCHAR(30)    DEFAULT NULL COMMENT 'ERP系统订单号',
    `order_date`           DATE           NOT NULL COMMENT '下单日期',
    `expected_delivery_date` DATE         DEFAULT NULL COMMENT '预计到货日期',
    `total_amount`         DECIMAL(14,4)  DEFAULT NULL COMMENT '订单总金额',
    `status`               VARCHAR(20)    NOT NULL DEFAULT 'CREATED' COMMENT '状态：CREATED/SUBMITTED/APPROVED/RECEIVED/CLOSED',
    `sync_status`          VARCHAR(20)    DEFAULT 'PENDING' COMMENT 'ERP同步状态：PENDING/SYNCED/FAILED',
    `created_by`           BIGINT(20)     NOT NULL COMMENT '创建人ID',
    `created_time`         DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`         DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`po_id`),
    UNIQUE KEY `uk_po_no` (`po_no`),
    CONSTRAINT `fk_po_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`supplier_id`),
    CONSTRAINT `fk_po_created_by` FOREIGN KEY (`created_by`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_po_status` CHECK (`status` IN ('CREATED', 'SUBMITTED', 'APPROVED', 'RECEIVED', 'CLOSED')),
    CONSTRAINT `ck_po_sync` CHECK (`sync_status` IN ('PENDING', 'SYNCED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购订单表';


-- 15. 采购订单明细表
DROP TABLE IF EXISTS `purchase_order_detail`;
CREATE TABLE `purchase_order_detail` (
    `detail_id`          BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    `po_id`              BIGINT(20)     NOT NULL COMMENT '采购订单ID',
    `material_id`        BIGINT(20)     NOT NULL COMMENT '物料ID',
    `quantity`           DECIMAL(12,2)  NOT NULL COMMENT '采购数量',
    `received_quantity`  DECIMAL(12,2)  NOT NULL DEFAULT 0 COMMENT '已收货数量',
    `unit_price`         DECIMAL(12,4)  NOT NULL COMMENT '采购单价',
    `amount`             DECIMAL(14,4)  NOT NULL COMMENT '小计金额',
    `expected_delivery_date` DATE       DEFAULT NULL COMMENT '预计到货日期',
    `status`             VARCHAR(20)    NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/PARTIAL/COMPLETED',
    `created_time`       DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`       DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`detail_id`),
    CONSTRAINT `fk_pod_po` FOREIGN KEY (`po_id`) REFERENCES `purchase_order` (`po_id`),
    CONSTRAINT `fk_pod_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `ck_pod_status` CHECK (`status` IN ('PENDING', 'PARTIAL', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='采购订单明细表';

-- ============================================================
-- 模块四：入库管理模块
-- ============================================================

-- 16. 入库单表
DROP TABLE IF EXISTS `inbound_document`;
CREATE TABLE `inbound_document` (
    `inbound_id`     BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '入库单ID',
    `inbound_no`     VARCHAR(30)    NOT NULL COMMENT '入库单编号',
    `inbound_type`   VARCHAR(20)    NOT NULL COMMENT '入库类型：PURCHASE/PRODUCTION/RETURN',
    `po_id`          BIGINT(20)     DEFAULT NULL COMMENT '关联采购订单ID',
    `storage_id`     BIGINT(20)     NOT NULL COMMENT '目标仓库ID',
    `operator_id`    BIGINT(20)     NOT NULL COMMENT '操作人ID',
    `inbound_date`   DATETIME       NOT NULL COMMENT '入库日期',
    `total_quantity` DECIMAL(12,2)  NOT NULL COMMENT '总数量',
    `status`         VARCHAR(20)    NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/QC_PENDING/QC_PASS/QC_REJECT/STORED',
    `sync_status`    VARCHAR(20)    DEFAULT 'PENDING' COMMENT 'ERP同步状态：PENDING/SYNCED/FAILED',
    `remark`         VARCHAR(500)   DEFAULT NULL COMMENT '备注',
    `created_time`   DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`   DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`inbound_id`),
    UNIQUE KEY `uk_inbound_no` (`inbound_no`),
    CONSTRAINT `fk_inbound_po` FOREIGN KEY (`po_id`) REFERENCES `purchase_order` (`po_id`),
    CONSTRAINT `fk_inbound_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`),
    CONSTRAINT `fk_inbound_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_inbound_status` CHECK (`status` IN ('DRAFT', 'QC_PENDING', 'QC_PASS', 'QC_REJECT', 'STORED')),
    CONSTRAINT `ck_inbound_sync` CHECK (`sync_status` IN ('PENDING', 'SYNCED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入库单表';


-- 17. 入库单明细表
DROP TABLE IF EXISTS `inbound_detail`;
CREATE TABLE `inbound_detail` (
    `detail_id`      BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    `inbound_id`     BIGINT(20)     NOT NULL COMMENT '入库单ID',
    `material_id`    BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`    BIGINT(20)     NOT NULL COMMENT '存放库位ID',
    `batch_no`       VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `quantity`       DECIMAL(12,2)  NOT NULL COMMENT '入库数量',
    `unit_price`     DECIMAL(12,4)  DEFAULT NULL COMMENT '入库单价',
    `total_amount`   DECIMAL(14,4)  DEFAULT NULL COMMENT '小计金额',
    `qc_result`      VARCHAR(20)    DEFAULT NULL COMMENT '检验结果：PASS/REJECT',
    `created_time`   DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`detail_id`),
    CONSTRAINT `fk_indetail_inbound` FOREIGN KEY (`inbound_id`) REFERENCES `inbound_document` (`inbound_id`),
    CONSTRAINT `fk_indetail_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_indetail_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`),
    CONSTRAINT `ck_indetail_qc` CHECK (`qc_result` IN ('PASS', 'REJECT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入库单明细表';


-- 18. 来料检验记录表
DROP TABLE IF EXISTS `qc_record`;
CREATE TABLE `qc_record` (
    `qc_id`              BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '检验记录ID',
    `inbound_detail_id`  BIGINT(20)     NOT NULL COMMENT '关联入库明细ID',
    `qc_no`              VARCHAR(30)    NOT NULL COMMENT '检验单编号',
    `qc_type`            VARCHAR(20)    NOT NULL COMMENT '检验类型：INCOMING/OUTGOING/PROCESS',
    `qc_staff_id`        BIGINT(20)     NOT NULL COMMENT '检验员ID',
    `sample_quantity`    DECIMAL(12,2)  NOT NULL COMMENT '抽检数量',
    `defect_quantity`    DECIMAL(12,2)  NOT NULL DEFAULT 0 COMMENT '缺陷数量',
    `defect_description` VARCHAR(500)   DEFAULT NULL COMMENT '缺陷描述',
    `qc_result`          VARCHAR(20)    NOT NULL COMMENT '检验结果：PASS/REJECT/CONDITIONAL',
    `qc_date`            DATETIME       NOT NULL COMMENT '检验日期',
    `attachment_url`     VARCHAR(200)   DEFAULT NULL COMMENT '检验报告附件URL',
    `created_time`       DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`       DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`qc_id`),
    UNIQUE KEY `uk_qc_no` (`qc_no`),
    CONSTRAINT `fk_qc_indetail` FOREIGN KEY (`inbound_detail_id`) REFERENCES `inbound_detail` (`detail_id`),
    CONSTRAINT `fk_qc_staff` FOREIGN KEY (`qc_staff_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_qc_type` CHECK (`qc_type` IN ('INCOMING', 'OUTGOING', 'PROCESS')),
    CONSTRAINT `ck_qc_result` CHECK (`qc_result` IN ('PASS', 'REJECT', 'CONDITIONAL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='来料检验记录表';

-- ============================================================
-- 模块五：库存管理模块
-- ============================================================

-- 19. 实时库存表
DROP TABLE IF EXISTS `inventory`;
CREATE TABLE `inventory` (
    `inventory_id`       BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '库存记录ID',
    `material_id`        BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`        BIGINT(20)     NOT NULL COMMENT '库位ID',
    `batch_no`           VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `quantity`           DECIMAL(12,2)  NOT NULL DEFAULT 0 COMMENT '当前库存数量',
    `locked_quantity`    DECIMAL(12,2)  NOT NULL DEFAULT 0 COMMENT '锁定数量',
    `last_inbound_time`  DATETIME       DEFAULT NULL COMMENT '最后入库时间',
    `last_outbound_time` DATETIME       DEFAULT NULL COMMENT '最后出库时间',
    `updated_time`       DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`inventory_id`),
    UNIQUE KEY `uk_inventory_unique` (`material_id`, `location_id`, `batch_no`),
    CONSTRAINT `fk_inv_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_inv_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实时库存表';


-- 20. 库存流水表
DROP TABLE IF EXISTS `inventory_transaction`;
CREATE TABLE `inventory_transaction` (
    `transaction_id`   BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '流水ID',
    `material_id`      BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`      BIGINT(20)     NOT NULL COMMENT '库位ID',
    `batch_no`         VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `transaction_type` VARCHAR(20)    NOT NULL COMMENT '流水类型：IN/OUT/ADJUST/LOCK/UNLOCK',
    `quantity`         DECIMAL(12,2)  NOT NULL COMMENT '变动数量（正增负减）',
    `before_quantity`  DECIMAL(12,2)  NOT NULL COMMENT '变动前库存',
    `after_quantity`   DECIMAL(12,2)  NOT NULL COMMENT '变动后库存',
    `reference_type`   VARCHAR(30)    NOT NULL COMMENT '关联单据类型：INBOUND/OUTBOUND/PICK/ADJUST',
    `reference_id`     BIGINT(20)     NOT NULL COMMENT '关联单据ID',
    `operator_id`      BIGINT(20)     NOT NULL COMMENT '操作人ID',
    `transaction_time` DATETIME       NOT NULL DEFAULT NOW() COMMENT '操作时间',
    `remark`           VARCHAR(500)   DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (`transaction_id`),
    KEY `idx_trans_material_time` (`material_id`, `transaction_time`),
    KEY `idx_trans_reference` (`reference_type`, `reference_id`),
    CONSTRAINT `fk_trans_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_trans_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`),
    CONSTRAINT `fk_trans_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_trans_type` CHECK (`transaction_type` IN ('IN', 'OUT', 'ADJUST', 'LOCK', 'UNLOCK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存流水表';


-- 21. 库存预警配置表
DROP TABLE IF EXISTS `inventory_warning_config`;
CREATE TABLE `inventory_warning_config` (
    `config_id`      BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '配置ID',
    `material_id`    BIGINT(20)     NOT NULL COMMENT '物料ID',
    `min_threshold`  DECIMAL(12,2)  DEFAULT NULL COMMENT '最低库存阈值',
    `max_threshold`  DECIMAL(12,2)  DEFAULT NULL COMMENT '最高库存阈值',
    `warn_type`      VARCHAR(20)    NOT NULL COMMENT '预警类型：LOW/HIGH/BOTH',
    `notify_roles`   VARCHAR(200)   DEFAULT NULL COMMENT '通知角色列表（逗号分隔）',
    `is_enabled`     TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '是否启用：0-禁用，1-启用',
    `updated_time`   DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`config_id`),
    UNIQUE KEY `uk_warn_material` (`material_id`),
    CONSTRAINT `fk_warn_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `ck_warn_type` CHECK (`warn_type` IN ('LOW', 'HIGH', 'BOTH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存预警配置表';

-- ============================================================
-- 模块六：出库管理模块
-- ============================================================

-- 22. 领料申请表
DROP TABLE IF EXISTS `pick_application`;
CREATE TABLE `pick_application` (
    `application_id`     BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '申请ID',
    `application_no`     VARCHAR(30)   NOT NULL COMMENT '申请编号',
    `material_id`        BIGINT(20)    DEFAULT NULL COMMENT '申请领用物料ID',
    `work_order_no`      VARCHAR(100)  NOT NULL COMMENT '物料名称/生产工单号',
    `prod_work_order_no` VARCHAR(64)   DEFAULT NULL COMMENT '生产工单号',
    `applicant_id`       BIGINT(20)    NOT NULL COMMENT '申请人ID（生产领料员）',
    `dept_id`            BIGINT(20)    NOT NULL COMMENT '申请部门ID（生产车间）',
    `approver_id`        BIGINT(20)    DEFAULT NULL COMMENT '自动绑定的分管仓库管理员ID',
    `approved_by`        BIGINT(20)    DEFAULT NULL COMMENT '实际审批人ID（分管仓管主管或紧急代审超级管理员）',
    `approved_time`      DATETIME      DEFAULT NULL COMMENT '实际审批时间',
    `expected_pick_date` DATE          NOT NULL COMMENT '期望领料日期',
    `status`             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/SUBMITTED/APPROVED/REJECTED/PICKING/COMPLETED/CANCELLED',
    `remark`             VARCHAR(500)  DEFAULT NULL COMMENT '备注',
    `created_time`       DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`       DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`application_id`),
    UNIQUE KEY `uk_app_no` (`application_no`),
    CONSTRAINT `fk_app_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_app_applicant` FOREIGN KEY (`applicant_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `fk_app_dept` FOREIGN KEY (`dept_id`) REFERENCES `department` (`dept_id`),
    CONSTRAINT `fk_app_approver` FOREIGN KEY (`approver_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `fk_app_approved_by` FOREIGN KEY (`approved_by`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_app_status` CHECK (`status` IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED', 'PICKING', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='领料申请表';


-- 23. 领料单表
DROP TABLE IF EXISTS `pick_document`;
CREATE TABLE `pick_document` (
    `pick_id`        BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '领料单ID',
    `pick_no`        VARCHAR(30)    NOT NULL COMMENT '领料单编号',
    `application_id` BIGINT(20)     NOT NULL COMMENT '关联申请ID',
    `storage_id`     BIGINT(20)     NOT NULL COMMENT '出库仓库ID',
    `operator_id`    BIGINT(20)     NOT NULL COMMENT '操作人ID（仓管员）',
    `pick_date`      DATETIME       NOT NULL COMMENT '领料日期',
    `total_quantity` DECIMAL(12,2)  NOT NULL COMMENT '总数量',
    `status`         VARCHAR(20)    NOT NULL DEFAULT 'CREATED' COMMENT '状态：CREATED/PICKING/CHECKING/COMPLETED/CANCELLED',
    `sync_status`    VARCHAR(20)    DEFAULT 'PENDING' COMMENT 'MES同步状态：PENDING/SYNCED/FAILED',
    `signed_by`      VARCHAR(50)    DEFAULT NULL COMMENT '签字确认人（生产领料员）',
    `signed_time`    DATETIME       DEFAULT NULL COMMENT '签字确认时间',
    `remark`         VARCHAR(500)   DEFAULT NULL COMMENT '备注',
    `created_time`   DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`   DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`pick_id`),
    UNIQUE KEY `uk_pick_no` (`pick_no`),
    CONSTRAINT `fk_pick_application` FOREIGN KEY (`application_id`) REFERENCES `pick_application` (`application_id`),
    CONSTRAINT `fk_pick_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`),
    CONSTRAINT `fk_pick_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_pick_status` CHECK (`status` IN ('CREATED', 'PICKING', 'CHECKING', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT `ck_pick_sync` CHECK (`sync_status` IN ('PENDING', 'SYNCED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='领料单表';


-- 24. 领料单明细表
DROP TABLE IF EXISTS `pick_detail`;
CREATE TABLE `pick_detail` (
    `detail_id`        BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    `pick_id`          BIGINT(20)     NOT NULL COMMENT '领料单ID',
    `material_id`      BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`      BIGINT(20)     NOT NULL COMMENT '出库库位ID',
    `batch_no`         VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `planned_quantity` DECIMAL(12,2)  NOT NULL COMMENT '计划领料数量',
    `actual_quantity`  DECIMAL(12,2)  DEFAULT NULL COMMENT '实际领料数量',
    `check_status`     VARCHAR(20)    DEFAULT 'PENDING' COMMENT '校验状态：PENDING/PASS/FAIL',
    `check_remark`     VARCHAR(200)   DEFAULT NULL COMMENT '校验备注',
    `created_time`     DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`     DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`detail_id`),
    CONSTRAINT `fk_pickdetail_pick` FOREIGN KEY (`pick_id`) REFERENCES `pick_document` (`pick_id`),
    CONSTRAINT `fk_pickdetail_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_pickdetail_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`),
    CONSTRAINT `ck_pickdetail_check` CHECK (`check_status` IN ('PENDING', 'PASS', 'FAIL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='领料单明细表';


-- 25. 出库单表
DROP TABLE IF EXISTS `outbound_document`;
CREATE TABLE `outbound_document` (
    `outbound_id`    BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '出库单ID',
    `outbound_no`    VARCHAR(30)    NOT NULL COMMENT '出库单编号',
    `outbound_type`  VARCHAR(20)    NOT NULL COMMENT '出库类型：SALE/PICK/RETURN',
    `pick_id`        BIGINT(20)     DEFAULT NULL COMMENT '关联领料单ID（领料出库时）',
    `sales_order_no` VARCHAR(30)    DEFAULT NULL COMMENT '销售订单号（销售出库时）',
    `customer_name`  VARCHAR(100)   DEFAULT NULL COMMENT '客户名称（销售出库时）',
    `storage_id`     BIGINT(20)     NOT NULL COMMENT '出库仓库ID',
    `operator_id`    BIGINT(20)     NOT NULL COMMENT '操作人ID（仓管员）',
    `outbound_date`  DATETIME       NOT NULL COMMENT '出库日期',
    `total_quantity` DECIMAL(12,2)  NOT NULL COMMENT '总数量',
    `status`         VARCHAR(20)    NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/OUTBOUND/COMPLETED',
    `sync_status`    VARCHAR(20)    DEFAULT 'PENDING' COMMENT 'ERP同步状态：PENDING/SYNCED/FAILED',
    `remark`         VARCHAR(500)   DEFAULT NULL COMMENT '备注',
    `created_time`   DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`   DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`outbound_id`),
    UNIQUE KEY `uk_outbound_no` (`outbound_no`),
    CONSTRAINT `fk_outbound_pick` FOREIGN KEY (`pick_id`) REFERENCES `pick_document` (`pick_id`),
    CONSTRAINT `fk_outbound_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`),
    CONSTRAINT `fk_outbound_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_outbound_status` CHECK (`status` IN ('DRAFT', 'OUTBOUND', 'COMPLETED')),
    CONSTRAINT `ck_outbound_sync` CHECK (`sync_status` IN ('PENDING', 'SYNCED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出库单表';


-- 26. 出库单明细表
DROP TABLE IF EXISTS `outbound_detail`;
CREATE TABLE `outbound_detail` (
    `detail_id`     BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    `outbound_id`   BIGINT(20)     NOT NULL COMMENT '出库单ID',
    `material_id`   BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`   BIGINT(20)     NOT NULL COMMENT '出库库位ID',
    `batch_no`      VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `quantity`      DECIMAL(12,2)  NOT NULL COMMENT '出库数量',
    `unit_price`    DECIMAL(12,4)  DEFAULT NULL COMMENT '出库单价',
    `total_amount`  DECIMAL(14,4)  DEFAULT NULL COMMENT '小计金额',
    `created_time`  DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`detail_id`),
    CONSTRAINT `fk_outdetail_outbound` FOREIGN KEY (`outbound_id`) REFERENCES `outbound_document` (`outbound_id`),
    CONSTRAINT `fk_outdetail_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_outdetail_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出库单明细表';

-- ============================================================
-- 模块七：成品管理模块
-- ============================================================

-- 27. 成品表
DROP TABLE IF EXISTS `finished_product`;
CREATE TABLE `finished_product` (
    `product_id`          BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '成品ID',
    `material_id`         BIGINT(20)     NOT NULL COMMENT '关联物料ID（成品类别）',
    `serial_no`           VARCHAR(30)    NOT NULL COMMENT '序列号',
    `thread_spec`         VARCHAR(20)    NOT NULL COMMENT '螺纹规格：M20/G1/4/NPT等',
    `range_min`           DECIMAL(10,3)  NOT NULL COMMENT '量程下限（MPa）',
    `range_max`           DECIMAL(10,3)  NOT NULL COMMENT '量程上限（MPa）',
    `accuracy_class`      DECIMAL(3,1)   NOT NULL COMMENT '精度等级：1.6/2.5等',
    `production_batch_no` VARCHAR(30)    DEFAULT NULL COMMENT '生产批次号',
    `production_date`     DATE           DEFAULT NULL COMMENT '生产日期',
    `qc_result`           VARCHAR(20)    DEFAULT NULL COMMENT '校验结果：PASS/FAIL',
    `qc_date`             DATETIME       DEFAULT NULL COMMENT '校验日期',
    `qc_staff_id`         BIGINT(20)     DEFAULT NULL COMMENT '校验员ID',
    `status`              VARCHAR(20)    NOT NULL DEFAULT 'IN_STOCK' COMMENT '状态：IN_STOCK/OUTBOUND/QC_FAIL',
    `created_time`        DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`        DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`product_id`),
    UNIQUE KEY `uk_product_serial_no` (`serial_no`),
    CONSTRAINT `fk_product_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_product_qc_staff` FOREIGN KEY (`qc_staff_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_product_qc` CHECK (`qc_result` IN ('PASS', 'FAIL')),
    CONSTRAINT `ck_product_status` CHECK (`status` IN ('IN_STOCK', 'OUTBOUND', 'QC_FAIL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成品表';


-- 28. 成品入库单表
DROP TABLE IF EXISTS `product_inbound`;
CREATE TABLE `product_inbound` (
    `inbound_id`     BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '入库单ID',
    `inbound_no`     VARCHAR(30)   NOT NULL COMMENT '入库单编号',
    `work_order_no`  VARCHAR(30)   NOT NULL COMMENT 'MES生产工单号',
    `storage_id`     BIGINT(20)    NOT NULL COMMENT '入库仓库ID（成品仓）',
    `operator_id`    BIGINT(20)    NOT NULL COMMENT '操作人ID（生产入库员）',
    `inbound_date`   DATETIME      NOT NULL COMMENT '入库日期',
    `total_quantity` INT(11)       NOT NULL COMMENT '入库总数量',
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/COMPLETED',
    `sync_status`    VARCHAR(20)   DEFAULT 'PENDING' COMMENT 'MES同步状态：PENDING/SYNCED/FAILED',
    `created_time`   DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`   DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`inbound_id`),
    UNIQUE KEY `uk_product_inbound_no` (`inbound_no`),
    CONSTRAINT `fk_pinbound_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`),
    CONSTRAINT `fk_pinbound_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_pinbound_status` CHECK (`status` IN ('DRAFT', 'COMPLETED')),
    CONSTRAINT `ck_pinbound_sync` CHECK (`sync_status` IN ('PENDING', 'SYNCED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成品入库单表';


-- 29. 成品校验记录表
DROP TABLE IF EXISTS `product_qc_record`;
CREATE TABLE `product_qc_record` (
    `qc_id`          BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '校验记录ID',
    `product_id`     BIGINT(20)     NOT NULL COMMENT '成品ID',
    `inbound_id`     BIGINT(20)     DEFAULT NULL COMMENT '关联成品入库单ID',
    `qc_no`          VARCHAR(30)    NOT NULL COMMENT '校验单编号',
    `equipment_id`   VARCHAR(30)    DEFAULT NULL COMMENT '校验设备ID（校验台）',
    `pressure_value` DECIMAL(10,3)  DEFAULT NULL COMMENT '检测压力值',
    `temperature`    DECIMAL(5,2)   DEFAULT NULL COMMENT '环境温度',
    `humidity`       DECIMAL(5,2)   DEFAULT NULL COMMENT '环境湿度',
    `deviation`      DECIMAL(5,3)   DEFAULT NULL COMMENT '误差值',
    `qc_result`      VARCHAR(20)    NOT NULL COMMENT '校验结果：PASS/FAIL',
    `qc_date`        DATETIME       NOT NULL COMMENT '校验日期',
    `qc_staff_id`    BIGINT(20)     NOT NULL COMMENT '校验员ID',
    `raw_data`       TEXT           DEFAULT NULL COMMENT '原始校验数据（JSON格式）',
    `created_time`   DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`qc_id`),
    UNIQUE KEY `uk_product_qc_no` (`qc_no`),
    CONSTRAINT `fk_pqc_product` FOREIGN KEY (`product_id`) REFERENCES `finished_product` (`product_id`),
    CONSTRAINT `fk_pqc_inbound` FOREIGN KEY (`inbound_id`) REFERENCES `product_inbound` (`inbound_id`),
    CONSTRAINT `fk_pqc_staff` FOREIGN KEY (`qc_staff_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_pqc_result` CHECK (`qc_result` IN ('PASS', 'FAIL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成品校验记录表';

-- ============================================================
-- 模块八：盘点管理模块
-- ============================================================

-- 30. 盘点单表
DROP TABLE IF EXISTS `inventory_count`;
CREATE TABLE `inventory_count` (
    `count_id`      BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '盘点单ID',
    `count_no`      VARCHAR(30)   NOT NULL COMMENT '盘点单编号',
    `count_type`    VARCHAR(20)   NOT NULL COMMENT '盘点类型：CYCLE/ANNUAL/SPOT',
    `storage_id`    BIGINT(20)    NOT NULL COMMENT '盘点仓库ID',
    `operator_id`   BIGINT(20)    NOT NULL COMMENT '盘点人ID（仓管员）',
    `counter_id`    BIGINT(20)    DEFAULT NULL COMMENT '复盘人ID',
    `count_date`    DATE          NOT NULL COMMENT '盘点日期',
    `status`        VARCHAR(20)   NOT NULL DEFAULT 'CREATED' COMMENT '状态：CREATED/COUNTING/REVIEW/COMPLETED',
    `total_items`   INT(11)       DEFAULT NULL COMMENT '盘点物料种类数',
    `diff_items`    INT(11)       DEFAULT NULL COMMENT '差异项数',
    `remark`        VARCHAR(500)  DEFAULT NULL COMMENT '备注',
    `created_time`  DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`  DATETIME      NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`count_id`),
    UNIQUE KEY `uk_count_no` (`count_no`),
    CONSTRAINT `fk_count_storage` FOREIGN KEY (`storage_id`) REFERENCES `storage` (`storage_id`),
    CONSTRAINT `fk_count_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `fk_count_counter` FOREIGN KEY (`counter_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_count_type` CHECK (`count_type` IN ('CYCLE', 'ANNUAL', 'SPOT')),
    CONSTRAINT `ck_count_status` CHECK (`status` IN ('CREATED', 'COUNTING', 'REVIEW', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='盘点单表';


-- 31. 盘点明细表
DROP TABLE IF EXISTS `count_detail`;
CREATE TABLE `count_detail` (
    `detail_id`       BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '明细ID',
    `count_id`        BIGINT(20)     NOT NULL COMMENT '盘点单ID',
    `material_id`     BIGINT(20)     NOT NULL COMMENT '物料ID',
    `location_id`     BIGINT(20)     NOT NULL COMMENT '库位ID',
    `batch_no`        VARCHAR(30)    DEFAULT NULL COMMENT '批次号',
    `system_quantity` DECIMAL(12,2)  NOT NULL COMMENT '系统账面数量',
    `actual_quantity` DECIMAL(12,2)  NOT NULL COMMENT '实际盘点数量',
    `diff_quantity`   DECIMAL(12,2)  DEFAULT NULL COMMENT '差异数量（实际-系统）',
    `diff_reason`     VARCHAR(200)   DEFAULT NULL COMMENT '差异原因',
    `review_status`   VARCHAR(20)    DEFAULT 'PENDING' COMMENT '复盘状态：PENDING/PASS/FAIL',
    `created_time`    DATETIME       NOT NULL DEFAULT NOW() COMMENT '创建时间',
    `updated_time`    DATETIME       NOT NULL DEFAULT NOW() ON UPDATE NOW() COMMENT '更新时间',
    PRIMARY KEY (`detail_id`),
    CONSTRAINT `fk_countdetail_count` FOREIGN KEY (`count_id`) REFERENCES `inventory_count` (`count_id`),
    CONSTRAINT `fk_countdetail_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `fk_countdetail_location` FOREIGN KEY (`location_id`) REFERENCES `location` (`location_id`),
    CONSTRAINT `ck_countdetail_review` CHECK (`review_status` IN ('PENDING', 'PASS', 'FAIL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='盘点明细表';

-- ============================================================
-- 模块九：质量追溯模块
-- ============================================================

-- 32. 追溯链记录表
DROP TABLE IF EXISTS `traceability_chain`;
CREATE TABLE `traceability_chain` (
    `trace_id`           BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '追溯记录ID',
    `product_id`         BIGINT(20)    NOT NULL COMMENT '成品ID',
    `trace_no`           VARCHAR(30)   NOT NULL COMMENT '追溯编号',
    `batch_no`           VARCHAR(30)   DEFAULT NULL COMMENT '成品批次号',
    `raw_material_batch` VARCHAR(30)   DEFAULT NULL COMMENT '原料批次号',
    `supplier_id`        BIGINT(20)    DEFAULT NULL COMMENT '供应商ID',
    `inbound_doc_no`     VARCHAR(30)   DEFAULT NULL COMMENT '入库单编号',
    `pick_doc_no`        VARCHAR(30)   DEFAULT NULL COMMENT '领料单编号',
    `work_order_no`      VARCHAR(30)   DEFAULT NULL COMMENT '生产工单号',
    `qc_record_no`       VARCHAR(30)   DEFAULT NULL COMMENT '校验记录编号',
    `outbound_doc_no`    VARCHAR(30)   DEFAULT NULL COMMENT '出库单编号',
    `customer_name`      VARCHAR(100)  DEFAULT NULL COMMENT '客户名称',
    `trace_data`         TEXT          DEFAULT NULL COMMENT '追溯数据（JSON）',
    `created_time`       DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`trace_id`),
    CONSTRAINT `fk_trace_product` FOREIGN KEY (`product_id`) REFERENCES `finished_product` (`product_id`),
    CONSTRAINT `fk_trace_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `supplier` (`supplier_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='追溯链记录表';


-- 33. 批次关系表
DROP TABLE IF EXISTS `batch_relationship`;
CREATE TABLE `batch_relationship` (
    `relation_id`    BIGINT(20)     NOT NULL AUTO_INCREMENT COMMENT '关系ID',
    `parent_batch_no` VARCHAR(30)   NOT NULL COMMENT '父批次号（成品批次）',
    `child_batch_no`  VARCHAR(30)   NOT NULL COMMENT '子批次号（原料批次）',
    `material_id`     BIGINT(20)    NOT NULL COMMENT '物料ID',
    `relation_type`   VARCHAR(20)   NOT NULL COMMENT '关系类型：PRODUCTION/ASSEMBLY',
    `quantity`        DECIMAL(12,2) DEFAULT NULL COMMENT '使用数量',
    `created_time`    DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`relation_id`),
    CONSTRAINT `fk_batchrel_material` FOREIGN KEY (`material_id`) REFERENCES `material` (`material_id`),
    CONSTRAINT `ck_batchrel_type` CHECK (`relation_type` IN ('PRODUCTION', 'ASSEMBLY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='批次关系表';

-- ============================================================
-- 模块十：系统集成模块
-- ============================================================

-- 34. ERP同步日志表
DROP TABLE IF EXISTS `erp_sync_log`;
CREATE TABLE `erp_sync_log` (
    `log_id`         BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `sync_type`      VARCHAR(30)   NOT NULL COMMENT '同步类型：PURCHASE_ORDER/SALES_ORDER/INVENTORY',
    `sync_direction` VARCHAR(10)   NOT NULL COMMENT '方向：IN/OUT',
    `reference_no`   VARCHAR(30)   NOT NULL COMMENT '关联单据编号',
    `request_data`   TEXT          DEFAULT NULL COMMENT '请求数据',
    `response_data`  TEXT          DEFAULT NULL COMMENT '响应数据',
    `sync_status`    VARCHAR(20)   NOT NULL COMMENT '状态：SUCCESS/FAILED/PENDING',
    `error_message`  TEXT          DEFAULT NULL COMMENT '错误信息',
    `retry_count`    INT(11)       DEFAULT 0 COMMENT '重试次数',
    `operator_id`    BIGINT(20)    DEFAULT NULL COMMENT '操作人ID',
    `created_time`   DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`log_id`),
    KEY `idx_erp_sync_status_time` (`sync_status`, `created_time`),
    CONSTRAINT `fk_erpsync_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_erp_sync_direction` CHECK (`sync_direction` IN ('IN', 'OUT')),
    CONSTRAINT `ck_erp_sync_status` CHECK (`sync_status` IN ('SUCCESS', 'FAILED', 'PENDING'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ERP同步日志表';


-- 35. MES同步日志表
DROP TABLE IF EXISTS `mes_sync_log`;
CREATE TABLE `mes_sync_log` (
    `log_id`         BIGINT(20)    NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `sync_type`      VARCHAR(30)   NOT NULL COMMENT '同步类型：WORK_ORDER/PICK_FEEDBACK/PRODUCT_INBOUND',
    `sync_direction` VARCHAR(10)   NOT NULL COMMENT '方向：IN/OUT',
    `reference_no`   VARCHAR(30)   NOT NULL COMMENT '关联单据编号',
    `request_data`   TEXT          DEFAULT NULL COMMENT '请求数据',
    `response_data`  TEXT          DEFAULT NULL COMMENT '响应数据',
    `sync_status`    VARCHAR(20)   NOT NULL COMMENT '状态：SUCCESS/FAILED/PENDING',
    `error_message`  TEXT          DEFAULT NULL COMMENT '错误信息',
    `retry_count`    INT(11)       DEFAULT 0 COMMENT '重试次数',
    `operator_id`    BIGINT(20)    DEFAULT NULL COMMENT '操作人ID',
    `created_time`   DATETIME      NOT NULL DEFAULT NOW() COMMENT '创建时间',
    PRIMARY KEY (`log_id`),
    KEY `idx_mes_sync_status_time` (`sync_status`, `created_time`),
    CONSTRAINT `fk_messync_operator` FOREIGN KEY (`operator_id`) REFERENCES `user` (`user_id`),
    CONSTRAINT `ck_mes_sync_direction` CHECK (`sync_direction` IN ('IN', 'OUT')),
    CONSTRAINT `ck_mes_sync_status` CHECK (`sync_status` IN ('SUCCESS', 'FAILED', 'PENDING'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='MES同步日志表';

ALTER TABLE inbound_document DROP CONSTRAINT ck_inbound_status;

ALTER TABLE inbound_document ADD CONSTRAINT ck_inbound_status 
CHECK (status IN ('DRAFT', 'QC_PENDING', 'QC_PASS', 'QC_REJECT', 'STORED', 'CANCELLED'));

ALTER TABLE outbound_document DROP CONSTRAINT ck_outbound_status;

ALTER TABLE outbound_document ADD CONSTRAINT ck_outbound_status
CHECK (status IN ('DRAFT', 'OUTBOUND', 'COMPLETED', 'CANCELLED'));