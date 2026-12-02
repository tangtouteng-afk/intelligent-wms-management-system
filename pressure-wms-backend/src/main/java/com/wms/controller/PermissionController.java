package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.entity.Permission;
import com.wms.service.PermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/permission")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    @PostMapping("/create")
    @RequiresPermissions("system:permission:create")
    public Result<Permission> create(@Valid @RequestBody Permission permission) {
        return Result.success(permissionService.create(permission));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("system:permission:list")
    public Result<Permission> getById(@PathVariable Long id) {
        return Result.success(permissionService.getById(id));
    }

    @GetMapping("/page")
    @RequiresPermissions("system:permission:list")
    public Result<PageResult<Permission>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.success(permissionService.page(pageNum, pageSize, keyword));
    }

    @GetMapping("/all")
    @RequiresPermissions("system:permission:list")
    public Result<List<Permission>> all() {
        return Result.success(permissionService.selectAll());
    }

    @GetMapping("/parent/{parentPermId}")
    @RequiresPermissions("system:permission:list")
    public Result<List<Permission>> getByParentId(@PathVariable Long parentPermId) {
        return Result.success(permissionService.selectByParentId(parentPermId));
    }

    @PutMapping("/update")
    @RequiresPermissions("system:permission:update")
    public Result<Boolean> update(@Valid @RequestBody Permission permission) {
        return Result.success(permissionService.update(permission));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("system:permission:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(permissionService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("system:permission:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(permissionService.deleteBatch(ids));
    }
}