package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.PickRequest;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.service.PickService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 领料管理 Controller 单元测试
 * 纯Mockito单元测试，不加载Spring上下文，无yml、MyBatis报错
 */
@ExtendWith(MockitoExtension.class)
class PickControllerTest {

    @Mock
    private PickService pickService;

    @InjectMocks
    private PickController pickController;

    private PickApplication pickApplication;
    private PickDetail pickDetail;
    private PickDocument pickDocument;
    private PickRequest pickRequest;

    @BeforeEach
    void setUp() {
        // 初始化领料申请主体
        pickApplication = new PickApplication();
        pickApplication.setApplicationId(1L);
        pickApplication.setStatus("DRAFT");
        pickApplication.setRemark("办公耗材领用");
        pickApplication.setCreatedTime(LocalDateTime.now());

        // 初始化领料明细
        pickDetail = new PickDetail();
        pickDetail.setDetailId(1L);
        pickDetail.setMaterialId(1001L);
        pickDetail.setPlannedQuantity(new BigDecimal("10"));
        pickDetail.setPickId(1L);

        // 封装请求入参
        pickRequest = new PickRequest();
        pickRequest.setApplication(pickApplication);

        // 初始化领料单（主键字段pickId，修复setId报错）
        pickDocument = new PickDocument();
        pickDocument.setPickId(1L);
        pickDocument.setPickNo("PK20260713001");
        pickDocument.setApplicationId(1L);
        pickDocument.setStorageId(1L);
        pickDocument.setOperatorId(1001L);
        pickDocument.setStatus("CREATED");
        pickDocument.setCreatedTime(LocalDateTime.now());
    }

    // ==================== 创建领料申请 ====================
    @Test
    @DisplayName("创建领料申请 - 成功")
    void createApplication_Success() {
        Result<Void> result = pickController.createApplication(pickRequest);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1))
                .createApplication(pickRequest.getApplication());
    }

    // ==================== 提交领料申请 ====================
    @Test
    @DisplayName("提交领料申请 - 成功")
    void submitApplication_Success() {
        Result<Void> result = pickController.submitApplication(1L);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).submitApplication(1L);
    }

    // ==================== 审批领料申请 ====================
    @Test
    @DisplayName("审批领料申请 - 成功")
    void approveApplication_Success() {
        Result<Void> result = pickController.approveApplication(1L);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).approveApplication(1L);
    }

    // ==================== 驳回领料申请 ====================
    @Test
    @DisplayName("驳回领料申请 - 携带备注")
    void rejectApplication_WithRemark() {
        Result<Void> result = pickController.rejectApplication(1L, "库存不足无法审批");

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).rejectApplication(1L, "库存不足无法审批");
    }

    @Test
    @DisplayName("驳回领料申请 - 无备注")
    void rejectApplication_NoRemark() {
        Result<Void> result = pickController.rejectApplication(1L, null);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).rejectApplication(1L, null);
    }

    // ==================== 分页查询领料申请 ====================
    @Test
    @DisplayName("分页查询领料申请 - 正常返回")
    void listApplications_Success() {
        PageResult<PickApplication> pageResult = new PageResult<>(1L, List.of(pickApplication));
        when(pickService.listApplications(any(PickApplication.class), eq(1), eq(10)))
                .thenReturn(pageResult);

        Result<PageResult<PickApplication>> result = pickController.listApplications(new PickApplication(), 1, 10);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(1, result.getData().getRows().size());
        verify(pickService, times(1)).listApplications(any(PickApplication.class), eq(1), eq(10));
    }

    // ==================== 根据ID查询领料申请 ====================
    @Test
    @DisplayName("根据ID查询领料申请 - 存在数据")
    void getApplicationById_Exist() {
        when(pickService.getApplicationById(1L)).thenReturn(pickApplication);

        Result<PickApplication> result = pickController.getApplicationById(1L);

        assertNotNull(result);
        assertNotNull(result.getData());
        assertEquals("DRAFT", result.getData().getStatus());
        verify(pickService, times(1)).getApplicationById(1L);
    }

    @Test
    @DisplayName("根据ID查询领料申请 - 无数据")
    void getApplicationById_NotFound() {
        when(pickService.getApplicationById(999L)).thenReturn(null);

        Result<PickApplication> result = pickController.getApplicationById(999L);

        assertNotNull(result);
        assertNull(result.getData());
        verify(pickService, times(1)).getApplicationById(999L);
    }

    // ==================== 创建领料单 ====================
    @Test
    @DisplayName("创建领料单 - 成功")
    void createPickDocument_Success() {
        when(pickService.createPickDocument(1L, 1L, 1001L)).thenReturn(pickDocument);

        Result<PickDocument> result = pickController.createPickDocument(1L, 1L, 1001L);

        assertNotNull(result);
        assertNotNull(result.getData());
        assertEquals("PK20260713001", result.getData().getPickNo());
        verify(pickService, times(1)).createPickDocument(1L, 1L, 1001L);
    }

    // ==================== 执行领料 ====================
    @Test
    @DisplayName("执行领料操作 - 成功")
    void executePick_Success() {
        List<PickDetail> detailList = List.of(pickDetail);
        Result<Void> result = pickController.executePick(1L, detailList, 1001L);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).executePick(1L, detailList, 1001L);
    }

    // ==================== 校验领料 ====================
    @Test
    @DisplayName("领料校验 - 成功")
    void checkPick_Success() {
        List<PickDetail> detailList = List.of(pickDetail);
        Result<Void> result = pickController.checkPick(1L, detailList);

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).checkPick(1L, detailList);
    }

    // ==================== 完成领料签字 ====================
    @Test
    @DisplayName("领料完结签字确认")
    void completePick_Success() {
        Result<Void> result = pickController.completePick(1L, "领料签收人张三");

        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(pickService, times(1)).completePick(1L, "领料签收人张三");
    }

    // ==================== 分页查询领料单 ====================
    @Test
    @DisplayName("分页查询领料单据")
    void listDocuments_Success() {
        PageResult<PickDocument> pageResult = new PageResult<>(1L, List.of(pickDocument));
        when(pickService.listDocuments(any(PickDocument.class), eq(1), eq(10)))
                .thenReturn(pageResult);

        Result<PageResult<PickDocument>> result = pickController.listDocuments(new PickDocument(), 1, 10);

        assertNotNull(result);
        assertEquals(1L, result.getData().getTotal());
        verify(pickService, times(1)).listDocuments(any(PickDocument.class), eq(1), eq(10));
    }

    // ==================== 根据ID查询领料单 ====================
    @Test
    @DisplayName("根据ID查询领料单详情")
    void getDocumentById_Success() {
        when(pickService.getDocumentById(1L)).thenReturn(pickDocument);

        Result<PickDocument> result = pickController.getDocumentById(1L);

        assertNotNull(result.getData());
        assertEquals("CREATED", result.getData().getStatus());
        verify(pickService, times(1)).getDocumentById(1L);
    }

    // ==================== 查询领料单明细 ====================
    @Test
    @DisplayName("根据领料单ID查询明细")
    void getDetailsByPickId_Success() {
        List<PickDetail> detailList = List.of(pickDetail);
        when(pickService.getDetailsByPickId(1L)).thenReturn(detailList);

        Result<List<PickDetail>> result = pickController.getDetailsByPickId(1L);

        assertNotNull(result.getData());
        assertEquals(1, result.getData().size());
        verify(pickService, times(1)).getDetailsByPickId(1L);
    }
}
