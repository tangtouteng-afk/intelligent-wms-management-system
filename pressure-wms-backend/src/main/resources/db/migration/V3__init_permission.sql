-- ============================================
-- WMS 权限系统初始化脚本（精简 5 角色 + 事件生命周期权限分离）
-- ============================================

-- 1. 初始化权限数据
INSERT INTO permission (perm_code, perm_name, resource_type, parent_perm_id) VALUES
('basic:user:list', '用户列表查看', 'button', NULL),
('basic:user:create', '用户新增', 'button', NULL),
('basic:user:update', '用户编辑', 'button', NULL),
('basic:user:delete', '用户删除', 'button', NULL),
('basic:material:list', '物料列表查看', 'button', NULL),
('basic:material:create', '物料新增', 'button', NULL),
('basic:material:update', '物料编辑', 'button', NULL),
('basic:material:delete', '物料删除', 'button', NULL),
('basic:warehouse:list', '仓库结构查看', 'button', NULL),
('basic:warehouse:edit', '仓库结构编辑', 'button', NULL),
('purchase:supplier:list', '供应商查看', 'button', NULL),
('purchase:supplier:create', '供应商新增', 'button', NULL),
('purchase:supplier:update', '供应商编辑', 'button', NULL),
('purchase:supplier:delete', '供应商删除', 'button', NULL),
('purchase:order:list', '采购订单查看', 'button', NULL),
('purchase:order:create', '采购订单新增', 'button', NULL),
('purchase:order:update', '采购订单编辑', 'button', NULL),
('purchase:order:delete', '采购订单删除', 'button', NULL),
('purchase:order:approve', '采购订单-审核', 'button', NULL),
('purchase:order:receive', '采购订单-到货收货', 'button', NULL),
('purchase:inbound:list', '入库管理-查看', 'button', NULL),
('purchase:inbound:create', '入库管理-新增入库', 'button', NULL),
('purchase:inbound:qc', '入库单-来料质检', 'button', NULL),
('purchase:inbound:store', '入库单-上架入库', 'button', NULL),
('inventory:stock:query', '库存查询', 'button', NULL),
('inventory:stock:adjust', '库存-手工调整', 'button', NULL),
('inventory:pick:list', '领料申请-查看', 'button', NULL),
('inventory:pick:apply', '领料申请-提交', 'button', NULL),
('inventory:pick:approve', '领料申请-审批', 'button', NULL),
('inventory:pick:execute', '领料单-执行发料', 'button', NULL),
('inventory:trace:query', '追溯管理-查看', 'button', NULL),
('outbound:manage:list', '出库管理-查看', 'button', NULL),
('outbound:manage:create', '出库管理-新增出库', 'button', NULL),
('outbound:manage:confirm', '出库单-确认出库', 'button', NULL),
('outbound:product:list', '成品管理-查看', 'button', NULL),
('outbound:product:create', '成品管理-新增', 'button', NULL),
('outbound:product:qc', '成品-质量检验', 'button', NULL),
('system:role:list', '角色管理-查看', 'button', NULL),
('system:role:create', '角色管理-新增', 'button', NULL),
('system:role:update', '角色管理-编辑', 'button', NULL),
('system:role:delete', '角色管理-删除', 'button', NULL),
('system:permission:list', '权限管理-查看', 'button', NULL),
('system:permission:create', '权限管理-新增', 'button', NULL),
('system:permission:update', '权限管理-编辑', 'button', NULL),
('system:permission:delete', '权限管理-删除', 'button', NULL),
('system:permission:assign', '权限管理-分配', 'button', NULL);

-- 2. 初始化 5 个精简角色
INSERT INTO role (role_code, role_name, description) VALUES
('admin', '超级管理员', '系统最高权限，负责系统运维、账号权限管理与采购订单审批'),
('purchaser', '采购员', '负责供应商维护、采购订单制单提交与到货收货'),
('storekeeper', '仓管员', '负责物料仓库维护、入库建单上架、领料审批发料、库存调账、成品登记与出库'),
('qc_inspector', '质检员', '负责来料质检、成品质检与质量追溯管理'),
('employee', '普通员工', '含财务与生产人员：可提交领料申请及全链路业务单据只读查询');

-- 3. 超级管理员：全部权限
INSERT INTO role_permission (role_id, perm_id)
SELECT r.role_id, p.perm_id
FROM role r, permission p
WHERE r.role_code = 'admin';

-- 4. 采购员
INSERT INTO role_permission (role_id, perm_id)
SELECT (SELECT role_id FROM role WHERE role_code = 'purchaser'), perm_id FROM permission
WHERE perm_code IN (
    'basic:material:list', 'basic:warehouse:list',
    'purchase:supplier:list', 'purchase:supplier:create', 'purchase:supplier:update',
    'purchase:order:list', 'purchase:order:create', 'purchase:order:update', 'purchase:order:receive',
    'purchase:inbound:list',
    'inventory:stock:query'
);

-- 5. 仓管员
INSERT INTO role_permission (role_id, perm_id)
SELECT (SELECT role_id FROM role WHERE role_code = 'storekeeper'), perm_id FROM permission
WHERE perm_code IN (
    'basic:material:list', 'basic:material:create', 'basic:material:update',
    'basic:warehouse:list', 'basic:warehouse:edit',
    'purchase:supplier:list',
    'purchase:order:list', 'purchase:order:receive',
    'purchase:inbound:list', 'purchase:inbound:create', 'purchase:inbound:store',
    'inventory:stock:query', 'inventory:stock:adjust',
    'inventory:pick:list', 'inventory:pick:approve', 'inventory:pick:execute',
    'inventory:trace:query',
    'outbound:product:list', 'outbound:product:create',
    'outbound:manage:list', 'outbound:manage:create', 'outbound:manage:confirm'
);

-- 6. 质检员
INSERT INTO role_permission (role_id, perm_id)
SELECT (SELECT role_id FROM role WHERE role_code = 'qc_inspector'), perm_id FROM permission
WHERE perm_code IN (
    'basic:material:list', 'basic:warehouse:list',
    'purchase:inbound:list', 'purchase:inbound:qc',
    'inventory:stock:query',
    'inventory:trace:query',
    'outbound:product:list', 'outbound:product:qc'
);

-- 7. 普通员工（含财务与生产领料）
INSERT INTO role_permission (role_id, perm_id)
SELECT (SELECT role_id FROM role WHERE role_code = 'employee'), perm_id FROM permission
WHERE perm_code IN (
    'basic:material:list', 'basic:warehouse:list',
    'purchase:supplier:list',
    'purchase:order:list',
    'purchase:inbound:list',
    'inventory:stock:query',
    'inventory:pick:list', 'inventory:pick:apply',
    'inventory:trace:query',
    'outbound:product:list',
    'outbound:manage:list'
);
