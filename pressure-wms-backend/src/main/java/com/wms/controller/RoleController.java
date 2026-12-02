package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.entity.Role;
import com.wms.service.RoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/role")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @PostMapping("/create")
    @RequiresPermissions("system:role:create")
    public Result<Role> create(@Valid @RequestBody Role role) {
        return Result.success(roleService.create(role));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("system:role:list")
    public Result<Role> getById(@PathVariable Long id) {
        return Result.success(roleService.getById(id));
    }

    @GetMapping("/page")
    @RequiresPermissions("system:role:list")
    public Result<PageResult<Role>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.success(roleService.page(pageNum, pageSize, keyword));
    }

    @GetMapping("/all")
    @RequiresPermissions("system:role:list")
    public Result<List<Role>> all() {
        return Result.success(roleService.selectAll());
    }

    @PutMapping("/update")
    @RequiresPermissions("system:role:update")
    public Result<Boolean> update(@Valid @RequestBody Role role) {
        return Result.success(roleService.update(role));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("system:role:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(roleService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("system:role:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(roleService.deleteBatch(ids));
    }

    // ---------- 角色-权限分配 ----------
    @PostMapping("/{roleId}/permissions")
    @RequiresPermissions("system:permission:assign")
    public Result<Void> assignPermissions(@PathVariable Long roleId, @RequestBody List<Long> permIds) {
        roleService.assignPermissions(roleId, permIds);
        return Result.success("权限分配成功", null);
    }

    @GetMapping("/{roleId}/permissions")
    @RequiresPermissions("system:permission:assign")
    public Result<List<Long>> getRolePermissionIds(@PathVariable Long roleId) {
        return Result.success(roleService.getRolePermissionIds(roleId));
    }
}