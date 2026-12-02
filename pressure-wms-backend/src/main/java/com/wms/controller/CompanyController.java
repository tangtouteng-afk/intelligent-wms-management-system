package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.entity.Company;
import com.wms.service.CompanyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/company")
@RequiredArgsConstructor
public class CompanyController {

    private final CompanyService companyService;

    @PostMapping("/create")
    @RequiresPermissions("basic:user:create")
    public Result<Company> create(@Valid @RequestBody Company company) {
        return Result.success(companyService.create(company));
    }

    @GetMapping("/{id}")
    @RequiresPermissions("basic:user:list")
    public Result<Company> getById(@PathVariable Long id) {
        return Result.success(companyService.getById(id));
    }

    @GetMapping("/code/{companyCode}")
    @RequiresPermissions("basic:user:list")
    public Result<Company> getByCode(@PathVariable String companyCode) {
        return Result.success(companyService.getByCode(companyCode));
    }

    @GetMapping("/page")
    @RequiresPermissions("basic:user:list")
    public Result<PageResult<Company>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.success(companyService.page(pageNum, pageSize, keyword));
    }

    @GetMapping("/list")
    @RequiresPermissions("basic:user:list")
    public Result<List<Company>> listAll() {
        return Result.success(companyService.listAll());
    }

    @PutMapping("/update")
    @RequiresPermissions("basic:user:update")
    public Result<Boolean> update(@Valid @RequestBody Company company) {
        return Result.success(companyService.update(company));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(companyService.delete(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(companyService.deleteBatch(ids));
    }
}