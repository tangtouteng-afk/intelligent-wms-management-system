package com.wms.service.impl;

import org.springframework.stereotype.Service;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.entity.User;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.InventoryService;
import com.wms.service.PickService;
import com.wms.service.pick.PickQuerySupport;
import com.wms.service.pick.PickStockOperations;
import com.wms.service.pick.PickApprovalPolicy;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 领料管理 Service 实现类：
 * <ul>
 *   <li>创建领料申请时根据所选物料自动绑定该物料的分管仓库管理员（{@code approverId}）；</li>
 *   <li>审批/驳回严格校验职责分离与分管权属：日常由对应分管仓库管理员审批，紧急情况下超级管理员（{@code admin}）可跨物料审批全部单据；</li>
 *   <li>打通「执行领料锁库 → 校验 → 完结实扣/失败释放 → 删单回滚」完整库存闭环，查询和关联展示由 PickQuerySupport 组装。</li>
 * </ul>
 */
@Service
public class PickServiceImpl implements PickService {

    private final PickApplicationMapper applicationMapper;
    private final PickDetailMapper detailMapper;
    private final PickDocumentMapper documentMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final PickQuerySupport queries;
    private final PickApprovalPolicy approvalPolicy;
    private final PickStockOperations stockOperations;

    public PickServiceImpl(PickApplicationMapper applicationMapper,
                           PickDetailMapper detailMapper,
                           PickDocumentMapper documentMapper,
                           InventoryService inventoryService) {
        this(applicationMapper, detailMapper, documentMapper, inventoryService, null, null, null, null);
    }

    @Autowired
    public PickServiceImpl(PickApplicationMapper applicationMapper,
                           PickDetailMapper detailMapper,
                           PickDocumentMapper documentMapper,
                           InventoryService inventoryService,
                           @Autowired(required = false) BasicDataCacheService basicDataCacheService,
                           @Autowired(required = false) MaterialMapper materialMapper,
                           @Autowired(required = false) UserMapper userMapper,
                           @Autowired(required = false) RoleMapper roleMapper) {
        this.applicationMapper = applicationMapper;
        this.detailMapper = detailMapper;
        this.documentMapper = documentMapper;
        this.basicDataCacheService = basicDataCacheService;
        this.queries = new PickQuerySupport(applicationMapper, documentMapper,
                basicDataCacheService, materialMapper, userMapper);
        this.approvalPolicy = new PickApprovalPolicy(basicDataCacheService, materialMapper, userMapper, roleMapper);
        this.stockOperations = new PickStockOperations(detailMapper, inventoryService);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createApplication(PickApplication application) {
        if (application == null) {
            throw new IllegalArgumentException("领料申请信息不能为空");
        }
        if (application.getQuantity() != null && (application.getQuantity().signum() <= 0 || application.getQuantity().stripTrailingZeros().scale() > 2)) {
            throw new BusinessException("申请数量须大于0，最多两位小数");
        }
        if (application.getApplicationNo() == null || application.getApplicationNo().trim().isEmpty()) {
            application.setApplicationNo(IdGenerator.generatePickApplicationNo());
        } else {
            application.setApplicationNo(application.getApplicationNo().trim());
        }
        if (application.getProdWorkOrderNo() == null || application.getProdWorkOrderNo().trim().isEmpty()) {
            application.setProdWorkOrderNo(IdGenerator.generateWorkOrderNo());
        } else {
            application.setProdWorkOrderNo(application.getProdWorkOrderNo().trim());
        }

        User loginUser = currentShiroUser();
        if (loginUser != null) {
            if (application.getApplicantId() == null) {
                application.setApplicantId(loginUser.getUserId());
            }
            if (application.getDeptId() == null) {
                application.setDeptId(loginUser.getDeptId());
            }
        }
        if (application.getExpectedPickDate() == null) {
            application.setExpectedPickDate(LocalDate.now());
        }

        approvalPolicy.bindMaterialAndApprover(application);

        if (application.getWorkOrderNo() == null || application.getWorkOrderNo().trim().isEmpty()) {
            throw new IllegalArgumentException("请选择领用物料");
        }
        if (application.getApplicantId() == null) {
            throw new IllegalArgumentException("申请人ID不能为空");
        }
        if (application.getDeptId() == null) {
            throw new IllegalArgumentException("申请部门ID不能为空");
        }

        application.setStatus("DRAFT");
        application.setCreatedTime(LocalDateTime.now());
        application.setUpdatedTime(LocalDateTime.now());

        int rows = applicationMapper.insert(application);
        if (rows != 1) {
            throw new IllegalStateException("领料申请创建失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitApplication(Long applicationId) {
        PickApplication application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw new BusinessException("领料申请不存在");
        }
        if (!"DRAFT".equals(application.getStatus())) {
            throw new BusinessException("当前状态不允许提交");
        }

        if (applicationMapper.updateStatusCas(applicationId, "DRAFT", "SUBMITTED") == 0) {
            throw new BusinessException("领料申请状态已变更，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveApplication(Long applicationId) {
        User current = currentShiroUser();
        approveApplicationAs(applicationId, current == null ? null : current.getUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveApplicationAs(Long applicationId, Long operatorUserId) {
        PickApplication application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw new BusinessException("领料申请不存在");
        }
        if (!"SUBMITTED".equals(application.getStatus())) {
            throw new BusinessException("当前状态不允许审批");
        }

        boolean emergencyOverride = approvalPolicy.checkAndDetermineEmergencyOverride(application, operatorUserId);
        String nextRemark = application.getRemark();
        if (emergencyOverride) {
            String tag = "【超管紧急审批】";
            if (nextRemark == null || nextRemark.trim().isEmpty()) {
                nextRemark = tag;
            } else if (!nextRemark.contains(tag)) {
                nextRemark = nextRemark + " " + tag;
            }
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = applicationMapper.updateApprovalStatusCas(
                applicationId, "SUBMITTED", "APPROVED", operatorUserId, now, nextRemark);
        if (updated == 0) {
            throw new BusinessException("领料申请状态已变更，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectApplication(Long applicationId, String remark) {
        User current = currentShiroUser();
        rejectApplicationAs(applicationId, remark, current == null ? null : current.getUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectApplicationAs(Long applicationId, String remark, Long operatorUserId) {
        PickApplication application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw new BusinessException("领料申请不存在");
        }
        if (!"SUBMITTED".equals(application.getStatus())) {
            throw new BusinessException("当前状态不允许驳回");
        }

        boolean emergencyOverride = approvalPolicy.checkAndDetermineEmergencyOverride(application, operatorUserId);
        String finalRemark = remark;
        if (emergencyOverride) {
            String tag = "【超管紧急驳回】";
            if (finalRemark == null || finalRemark.trim().isEmpty()) {
                finalRemark = tag;
            } else if (!finalRemark.contains(tag)) {
                finalRemark = tag + finalRemark;
            }
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = applicationMapper.updateApprovalStatusCas(
                applicationId, "SUBMITTED", "REJECTED", operatorUserId, now, finalRemark);
        if (updated == 0) {
            throw new BusinessException("领料申请状态已变更，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteApplication(Long applicationId) {
        if (applicationId == null) {
            throw new IllegalArgumentException("领料申请ID不能为空");
        }

        PickApplication application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw new BusinessException("领料申请不存在");
        }

        List<PickDocument> documents = documentMapper.selectByApplicationId(applicationId);
        if (documents != null && !documents.isEmpty()) {
            for (PickDocument document : documents) {
                deleteDocumentData(document, false);
            }
        }

        int rows = applicationMapper.deleteById(applicationId);
        if (rows != 1) {
            throw new BusinessException("领料申请删除失败");
        }
    }

    @Override
    public PageResult<PickApplication> listApplications(PickApplication application, int page, int size) {
        return queries.listApplications(application, page, size);
    }

    @Override
    public PickApplication getApplicationById(Long applicationId) {
        return queries.getApplicationById(applicationId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PickDocument createPickDocument(Long applicationId, Long storageId, Long operatorId) {
        PickApplication application = applicationMapper.selectById(applicationId);
        if (application == null) {
            throw new BusinessException("领料申请不存在");
        }
        if (!"APPROVED".equals(application.getStatus())) {
            throw new BusinessException("领料申请未审批，无法创建领料单");
        }
        if (storageId == null) {
            throw new IllegalArgumentException("出库仓库ID不能为空");
        }
        if (operatorId == null) {
            User cur = currentShiroUser();
            if (cur != null) {
                operatorId = cur.getUserId();
            }
        }
        if (operatorId == null) {
            throw new IllegalArgumentException("操作人ID不能为空");
        }

        String pickNo = IdGenerator.generatePickNo();

        PickDocument document = new PickDocument();
        document.setPickNo(pickNo);
        document.setApplicationId(applicationId);
        document.setStorageId(storageId);
        document.setOperatorId(operatorId);
        document.setPickDate(LocalDateTime.now());
        document.setTotalQuantity(BigDecimal.ZERO);
        document.setStatus("CREATED");
        document.setSyncStatus("PENDING");
        document.setCreatedTime(LocalDateTime.now());
        document.setUpdatedTime(LocalDateTime.now());

        int rows = documentMapper.insert(document);
        if (rows != 1) {
            throw new BusinessException("领料单创建失败");
        }

        application.setStatus("PICKING");
        application.setUpdatedTime(LocalDateTime.now());
        applicationMapper.updateById(application);

        return document;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void executePick(Long pickId, List<PickDetail> details, Long operatorId) {
        PickDocument document = documentMapper.selectById(pickId);
        if (document == null) {
            throw new BusinessException("领料单不存在");
        }
        if (!"CREATED".equals(document.getStatus())) {
            throw new BusinessException("只有已创建的领料单可以执行领料");
        }
        if (details == null || details.isEmpty()) {
            throw new IllegalArgumentException("领料明细不能为空");
        }
        if (operatorId == null) {
            throw new IllegalArgumentException("操作人ID不能为空");
        }

        for (PickDetail detail : details) {
            stockOperations.validatePickDetail(detail);
            if (basicDataCacheService != null) {
                com.wms.entity.Location location = basicDataCacheService.getLocation(detail.getLocationId());
                if (location == null || !Objects.equals(location.getStorageId(), document.getStorageId()) || Integer.valueOf(0).equals(location.getStatus())) {
                    throw new BusinessException("领料库位须属于单据仓库且已启用");
                }
            }
        }

        PickApplication source = applicationMapper.selectById(document.getApplicationId());
        if (source != null) {
            BigDecimal planned = details.stream().map(PickDetail::getPlannedQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (details.stream().anyMatch(d -> source.getMaterialId() != null && !source.getMaterialId().equals(d.getMaterialId()))
                    || (source.getQuantity() != null && planned.compareTo(source.getQuantity()) > 0)) {
                throw new BusinessException("领料物料或计划总量超出申请范围");
            }
        }

        int casRows = documentMapper.updateStatusCas(pickId, "CREATED", "PICKING");
        if (casRows == 0) {
            throw new BusinessException("领料单已被并发处理，请勿重复执行领料");
        }

        BigDecimal totalQuantity = stockOperations.reserveDetails(document, details, operatorId);

        document.setTotalQuantity(totalQuantity);
        document.setStatus("PICKING");
        document.setUpdatedTime(LocalDateTime.now());
        documentMapper.updateById(document);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void checkPick(Long pickId, List<PickDetail> details) {
        PickDocument document = documentMapper.selectById(pickId);
        if (document == null) {
            throw new BusinessException("领料单不存在");
        }
        if (!"PICKING".equals(document.getStatus())) {
            throw new BusinessException("只有领料中的单据可以校验");
        }
        if (details == null || details.isEmpty()) {
            throw new IllegalArgumentException("校验明细不能为空");
        }

        int casRows = documentMapper.updateStatusCas(pickId, "PICKING", "CHECKING");
        if (casRows == 0) {
            throw new BusinessException("领料单状态已变更，请刷新后重试");
        }

        for (PickDetail detail : details) {
            if (detail.getDetailId() == null) {
                throw new IllegalArgumentException("领料明细ID不能为空");
            }
            if (detail.getActualQuantity() == null) {
                throw new IllegalArgumentException("实际领料数量不能为空");
            }
            if (detail.getActualQuantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("实际领料数量不能小于0");
            }
            if (!"PASS".equals(detail.getCheckStatus()) && !"FAIL".equals(detail.getCheckStatus())) {
                throw new IllegalArgumentException("校验结果只能是PASS或FAIL");
            }

            PickDetail existing = detailMapper.selectById(detail.getDetailId());
            if (existing == null) {
                throw new BusinessException("领料明细不存在");
            }
            if (existing.getPickId() != null && !existing.getPickId().equals(pickId)) {
                throw new IllegalArgumentException("领料明细不属于当前领料单");
            }

            existing.setActualQuantity(detail.getActualQuantity());
            existing.setCheckStatus(detail.getCheckStatus());
            existing.setCheckRemark(detail.getCheckRemark());
            existing.setUpdatedTime(LocalDateTime.now());
            detailMapper.updateById(existing);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completePick(Long pickId, String signedBy) {
        PickDocument document = documentMapper.selectById(pickId);
        if (document == null) {
            throw new BusinessException("领料单不存在");
        }
        if (!"CHECKING".equals(document.getStatus())) {
            throw new BusinessException("只有校验中的领料单可以完成");
        }
        if (signedBy == null || signedBy.trim().isEmpty()) {
            throw new IllegalArgumentException("签字确认人不能为空");
        }

        int casRows = documentMapper.updateStatusCas(pickId, "CHECKING", "COMPLETED");
        if (casRows == 0) {
            throw new BusinessException("领料单状态已变更，请勿重复完成");
        }

        List<PickDetail> details = detailMapper.selectByPickId(pickId);
        stockOperations.completeDetails(document, details);

        document.setStatus("COMPLETED");
        document.setSignedBy(signedBy);
        document.setSignedTime(LocalDateTime.now());
        document.setUpdatedTime(LocalDateTime.now());
        documentMapper.updateById(document);

        PickApplication application = applicationMapper.selectById(document.getApplicationId());
        if (application != null) {
            application.setStatus("COMPLETED");
            application.setUpdatedTime(LocalDateTime.now());
            applicationMapper.updateById(application);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDocument(Long pickId) {
        if (pickId == null) {
            throw new IllegalArgumentException("领料单ID不能为空");
        }

        PickDocument document = documentMapper.selectById(pickId);
        if (document == null) {
            throw new BusinessException("领料单不存在");
        }

        deleteDocumentData(document, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPick(Long pickId, PickReturnRequest request, Long operatorId) {
        if (pickId == null) {
            throw new IllegalArgumentException("领料单ID不能为空");
        }
        PickDocument document = documentMapper.selectByIdForUpdate(pickId);
        if (document == null) {
            throw new BusinessException("领料单不存在");
        }
        if (!"COMPLETED".equals(document.getStatus())) {
            throw new BusinessException("只有已完成的领料单才能执行退料操作");
        }
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("退料明细不能为空");
        }
        if (request.getReason() == null || request.getReason().trim().isEmpty()) {
            throw new BusinessException("退料原因不能为空");
        }

        if (operatorId == null) {
            throw new BusinessException("请重新登录后退料");
        }
        String reason = request.getReason().trim();
        String requestId = request.getRequestId();
        if (requestId != null) {
            if (!requestId.matches("[a-zA-Z0-9_-]{1,64}")) {
                throw new BusinessException("退料请求编号无效");
            }
            String signature = returnFingerprint(request, reason);
            String previous = documentMapper.findReturnFingerprint(pickId, operatorId, requestId);
            if (previous != null) {
                if (!previous.equals(signature)) {
                    throw new BusinessException("本次请求编号已用于其他退料内容，请重新打开退料窗口");
                }
                return;
            }
            documentMapper.recordReturnRequest(pickId, operatorId, requestId, signature);
        }
        stockOperations.returnItems(document, request.getItems(), operatorId, reason);
        document.setUpdatedTime(LocalDateTime.now());
        documentMapper.updateById(document);
    }

    private static String returnFingerprint(PickReturnRequest request, String reason) {
        StringBuilder payload = new StringBuilder().append(reason.length()).append(':').append(reason);
        for (var item : request.getItems()) {
            if (item == null || item.getDetailId() == null) continue;
            BigDecimal quantity = item.getReturnQuantity();
            if (quantity != null && quantity.signum() != 0) {
                payload.append('|').append(item.getDetailId()).append('=').append(quantity.stripTrailingZeros());
            }
        }
        try {
            byte[] bytes = payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public PageResult<PickDocument> listDocuments(PickDocument pickDocument, int page, int size) {
        return queries.listDocuments(pickDocument, page, size);
    }

    @Override
    public PickDocument getDocumentById(Long pickId) {
        return queries.getDocumentById(pickId);
    }

    @Override
    public List<PickDetail> getDetailsByPickId(Long pickId) {
        List<PickDetail> details = detailMapper.selectByPickId(pickId);
        var byId = details.stream().collect(java.util.stream.Collectors.toMap(PickDetail::getDetailId, d -> d));
        for (var entry : detailMapper.selectReturns(pickId)) {
            var detail = byId.get(entry.getDetailId());
            if (detail != null) detail.getReturns().add(entry);
        }
        return details;
    }

    private static User currentShiroUser() {
        try {
            return ShiroUtils.getCurrentUser();
        } catch (Exception e) {
            return null;
        }
    }

    private void deleteDocumentData(PickDocument document, boolean restoreApplicationStatus) {
        if ("COMPLETED".equals(document.getStatus())) {
            throw new BusinessException("已完成的领料单不允许删除，请使用退料流程冲销");
        }
        Long pickId = document.getPickId();
        List<PickDetail> details = detailMapper.selectByPickId(pickId);

        stockOperations.rollbackInventoryBeforeDelete(document, details);

        if (details != null && !details.isEmpty()) {
            detailMapper.deleteByPickId(pickId);
        }

        int rows = documentMapper.deleteById(pickId);
        if (rows != 1) {
            throw new BusinessException("领料单删除失败");
        }

        if (restoreApplicationStatus) {
            PickApplication application = applicationMapper.selectById(document.getApplicationId());
            if (application != null) {
                application.setStatus("APPROVED");
                application.setUpdatedTime(LocalDateTime.now());
                applicationMapper.updateById(application);
            }
        }
    }

}
