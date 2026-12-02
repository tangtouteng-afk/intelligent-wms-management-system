package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.entity.Department;
import com.wms.service.DepartmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/department")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @PostMapping("/create")
    @RequiresPermissions("basic:user:create")
    public Result<Department> create(@Valid @RequestBody Department department) {
        return Result.success(departmentService.create(department));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("basic:user:list")
    public Result<Department> getById(@PathVariable Long id) {
        return Result.success(departmentService.getById(id));
    }

    @GetMapping("/code/{deptCode}")
    @RequiresPermissions("basic:user:list")
    public Result<Department> getByCode(@PathVariable String deptCode) {
        return Result.success(departmentService.getByCode(deptCode));
    }

    @GetMapping("/list")
    @RequiresPermissions("basic:user:list")
    public Result<List<Department>> list(@RequestParam(required = false) Long companyId) {
        if (companyId != null) {
            return Result.success(departmentService.listByCompany(companyId));
        }
        return Result.success(departmentService.listAll());
    }

    @GetMapping("/page")
    @RequiresPermissions("basic:user:list")
    public Result<PageResult<Department>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long companyId) {
        return Result.success(departmentService.page(pageNum, pageSize, keyword, companyId));
    }

    @PutMapping("/update")
    @RequiresPermissions("basic:user:update")
    public Result<Boolean> update(@Valid @RequestBody Department department) {
        return Result.success(departmentService.update(department));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(departmentService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(departmentService.deleteBatch(ids));
    }
}