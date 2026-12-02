package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.SupplierRequest;
import com.wms.dto.SupplierResponse;
import com.wms.service.SupplierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/supplier")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;

    @PostMapping("/create")
    @RequiresPermissions("purchase:supplier:create")
    public Result<SupplierResponse> create(@Valid @RequestBody SupplierRequest request) {
        return Result.success(supplierService.create(request));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("purchase:supplier:list")
    public Result<SupplierResponse> getById(@PathVariable Long id) {
        return Result.success(supplierService.getById(id));
    }

    @GetMapping("/code/{supplierCode}")
    @RequiresPermissions("purchase:supplier:list")
    public Result<SupplierResponse> getByCode(@PathVariable String supplierCode) {
        return Result.success(supplierService.getByCode(supplierCode));
    }

    @GetMapping("/page")
    @RequiresPermissions("purchase:supplier:list")
    public Result<PageResult<SupplierResponse>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.success(supplierService.page(pageNum, pageSize, keyword));
    }

    @GetMapping("/list")
    @RequiresPermissions("purchase:supplier:list")
    public Result<List<SupplierResponse>> listAll() {
        return Result.success(supplierService.listAll());
    }

    @PutMapping("/update")
    @RequiresPermissions("purchase:supplier:update")
    public Result<Boolean> update(@Valid @RequestBody SupplierRequest request) {
        return Result.success(supplierService.update(request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("purchase:supplier:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(supplierService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("purchase:supplier:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(supplierService.deleteBatch(ids));
    }
}