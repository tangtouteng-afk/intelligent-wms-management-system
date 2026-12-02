INSERT IGNORE INTO permission (perm_code, perm_name, resource_type) VALUES
    ('inventory:count:edit', '盘点-建单维护', 'button'),
    ('inventory:count:input', '盘点-实盘录入', 'button'),
    ('inventory:count:review', '盘点-审核调账', 'button');

INSERT IGNORE INTO role_permission (role_id, perm_id)
SELECT r.role_id, p.perm_id
FROM role r CROSS JOIN permission p
WHERE (r.role_code = 'admin' AND p.perm_code IN ('inventory:count:edit', 'inventory:count:input', 'inventory:count:review'))
   OR (r.role_code = 'storekeeper' AND p.perm_code IN ('inventory:count:edit', 'inventory:count:input'));
