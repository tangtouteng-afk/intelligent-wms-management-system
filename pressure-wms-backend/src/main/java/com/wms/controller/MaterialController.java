package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.MaterialRequest;
import com.wms.dto.MaterialResponse;
import com.wms.service.MaterialService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/material")
@RequiredArgsConstructor
public class MaterialController {

    private final MaterialService materialService;

    @PostMapping("/create")
    @RequiresPermissions("basic:material:create")
    public Result<MaterialResponse> create(@Valid @RequestBody MaterialRequest request) {
        return Result.success(materialService.create(request));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("basic:material:list")
    public Result<MaterialResponse> getById(@PathVariable Long id) {
        return Result.success(materialService.getById(id));
    }

    @GetMapping("/page")
    @RequiresPermissions("basic:material:list")
    public Result<PageResult<MaterialResponse>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category) {
        return Result.success(materialService.page(pageNum, pageSize, keyword, category));
    }

    @GetMapping("/list")
    @RequiresPermissions("basic:material:list")
    public Result<List<MaterialResponse>> listAll() {
        return Result.success(materialService.listAll());
    }

    @PutMapping("/update")
    @RequiresPermissions("basic:material:update")
    public Result<Boolean> update(@Valid @RequestBody MaterialRequest request) {
        return Result.success(materialService.update(request));
    }

    @PutMapping("/{id}/status")
    @RequiresPermissions("basic:material:update")
    public Result<Boolean> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        return Result.success(materialService.updateStatus(id, status));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("basic:material:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(materialService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("basic:material:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(materialService.deleteBatch(ids));
    }
}