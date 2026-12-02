INSERT INTO permission(perm_code,perm_name,resource_type)
VALUES('integration:sync:write','ERP/MES同步管理','api');
INSERT INTO role_permission(role_id,perm_id)
SELECT r.role_id,p.perm_id FROM role r JOIN permission p ON p.perm_code='integration:sync:write'
WHERE r.role_code='admin';
