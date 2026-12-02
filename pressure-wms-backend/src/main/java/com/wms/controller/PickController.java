package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.MaterialResponse;
import com.wms.dto.PickRequest;
import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.service.MaterialService;
import com.wms.service.PickService;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 领料管理 Controller
 */
@RestController
@RequestMapping("/api/pick")
public class PickController {

    @Autowired
    private PickService pickService;

    @Autowired(required = false)
    private MaterialService materialService;

    /**
     * 查询可领用的启用物料下拉列表（携带自动绑定的分管仓库管理员信息）
     */
    @GetMapping("/material-options")
    @RequiresPermissions("inventory:pick:list")
    public Result<List<MaterialResponse>> listMaterialOptions() {
        if (materialService == null) {
            return Result.success(Collections.emptyList());
        }
        List<MaterialResponse> enabled = materialService.listAll().stream()
                .filter(m -> m.getStatus() == null || m.getStatus() == 1)
                .collect(Collectors.toList());
        return Result.success(enabled);
    }

    /**
     * 创建领料申请
     */
    @PostMapping("/application")
    @RequiresPermissions("inventory:pick:apply")
    public Result<Void> createApplication(@RequestBody PickRequest pickRequest) {
        pickService.createApplication(pickRequest.getApplication());
        return Result.success("领料申请创建成功", null);
    }

    /**
     * 提交领料申请
     */
    @PutMapping("/application/{id}/submit")
    @RequiresPermissions("inventory:pick:apply")
    public Result<Void> submitApplication(@PathVariable("id") Long id) {
        pickService.submitApplication(id);
        return Result.success("领料申请提交成功", null);
    }

    /**
     * 审批领料申请（修复权限漏洞：仅拥有 inventory:pick:approve 的分管仓库管理员或超级管理员可调用）
     */
    @PutMapping("/application/{id}/approve")
    @RequiresPermissions("inventory:pick:approve")
    public Result<Void> approveApplication(@PathVariable("id") Long id) {
        pickService.approveApplication(id);
        return Result.success("领料申请审批成功", null);
    }

    /**
     * 驳回领料申请（修复权限漏洞：仅拥有 inventory:pick:approve 的分管仓库管理员或超级管理员可调用）
     */
    @PutMapping("/application/{id}/reject")
    @RequiresPermissions("inventory:pick:approve")
    public Result<Void> rejectApplication(@PathVariable("id") Long id,
                                          @RequestParam(required = false) String remark) {
        pickService.rejectApplication(id, remark);
        return Result.success("领料申请已驳回", null);
    }

    /**
     * 删除领料申请
     */
    @DeleteMapping("/application/{id}")
    @RequiresPermissions("inventory:pick:delete")
    public Result<Void> deleteApplication(@PathVariable("id") Long id) {
        pickService.deleteApplication(id);
        return Result.success("领料申请删除成功", null);
    }

    /**
     * 分页查询领料申请
     */
    @GetMapping("/application/list")
    @RequiresPermissions("inventory:pick:list")
    public Result<PageResult<PickApplication>> listApplications(PickApplication application,
                                                                 @RequestParam(defaultValue = "1") int page,
                                                                 @RequestParam(defaultValue = "10") int size) {
        PageResult<PickApplication> result = pickService.listApplications(application, page, size);
        return Result.success(result);
    }

    /**
     * 根据ID查询领料申请
     */
    @GetMapping("/application/{id}")
    @RequiresPermissions("inventory:pick:list")
    public Result<PickApplication> getApplicationById(@PathVariable("id") Long id) {
        PickApplication application = pickService.getApplicationById(id);
        return Result.success(application);
    }

    /**
     * 创建领料单
     */
    @PostMapping("/document")
    @RequiresPermissions("inventory:pick:execute")
    public Result<PickDocument> createPickDocument(@RequestParam Long applicationId,
                                                    @RequestParam Long storageId,
                                                    @RequestParam(required = false) Long operatorId) {
        Long resolvedOperator = operatorId != null ? operatorId : com.wms.util.ShiroUtils.getCurrentUserId();
        PickDocument document = pickService.createPickDocument(applicationId, storageId, resolvedOperator);
        return Result.success("领料单创建成功", document);
    }

    /**
     * 执行领料
     */
    @PostMapping("/document/{id}/execute")
    @RequiresPermissions("inventory:pick:execute")
    public Result<Void> executePick(@PathVariable("id") Long id,
                                    @RequestBody List<PickDetail> details,
                                    @RequestParam(required = false) Long operatorId) {
        Long resolvedOperator = operatorId != null ? operatorId : com.wms.util.ShiroUtils.getCurrentUserId();
        pickService.executePick(id, details, resolvedOperator);
        return Result.success("领料执行成功", null);
    }

    /**
     * 校验领料
     */
    @PutMapping("/document/{id}/check")
    @RequiresPermissions("inventory:pick:execute")
    public Result<Void> checkPick(@PathVariable("id") Long id,
                                  @RequestBody List<PickDetail> details) {
        pickService.checkPick(id, details);
        return Result.success("领料校验成功", null);
    }

    /**
     * 完成领料
     */
    @PutMapping("/document/{id}/complete")
    @RequiresPermissions("inventory:pick:execute")
    public Result<Void> completePick(@PathVariable("id") Long id,
                                     @RequestParam String signedBy) {
        pickService.completePick(id, signedBy);
        return Result.success("领料完成", null);
    }

    /**
     * 删除领料单
     */
    @DeleteMapping("/document/{id}")
    @RequiresPermissions("inventory:pick:execute")
    public Result<Void> deleteDocument(@PathVariable("id") Long id) {
        pickService.deleteDocument(id);
        return Result.success("领料单删除成功", null);
    }

    /**
     * 领料退料（冲销）
     */
    @PostMapping("/document/{id}/return")
    @RequiresPermissions("inventory:pick:execute")
    public Result<Void> returnPick(@PathVariable("id") Long id,
                                   @RequestBody PickReturnRequest request) {
        pickService.returnPick(id, request, com.wms.util.ShiroUtils.getCurrentUserId());
        return Result.success("领料退料成功", null);
    }

    /**
     * 分页查询领料单
     */
    @GetMapping("/document/list")
    @RequiresPermissions("inventory:pick:list")
    public Result<PageResult<PickDocument>> listDocuments(PickDocument pickDocument,
                                                           @RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(defaultValue = "10") int size) {
        PageResult<PickDocument> result = pickService.listDocuments(pickDocument, page, size);
        return Result.success(result);
    }

    /**
     * 根据ID查询领料单
     */
    @GetMapping("/document/{id}")
    @RequiresPermissions("inventory:pick:list")
    public Result<PickDocument> getDocumentById(@PathVariable("id") Long id) {
        PickDocument document = pickService.getDocumentById(id);
        return Result.success(applicationOrDoc(document));
    }

    private static PickDocument applicationOrDoc(PickDocument doc) {
        return doc;
    }

    /**
     * 查询领料单明细
     */
    @GetMapping("/document/{id}/details")
    @RequiresPermissions("inventory:pick:list")
    public Result<List<PickDetail>> getDetailsByPickId(@PathVariable("id") Long id) {
        List<PickDetail> details = pickService.getDetailsByPickId(id);
        return Result.success(details);
    }
}
