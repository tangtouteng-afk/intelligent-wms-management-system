package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.BatchRelationshipRequest;
import com.wms.dto.TraceRequest;
import com.wms.dto.TraceResponse;
import com.wms.entity.FinishProduct;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;

import java.util.List;

/**
 * 追溯管理 Service 接口
 */
public interface TraceService {

    // ==================== 追溯记录 ====================

    void createTrace(TraceRequest request);

    TraceResponse getByTraceNo(String traceNo);

    TraceResponse getByProductId(Long productId);

    PageResult<TraceResponse> listTraces(TraceRequest request);

    List<TraceResponse> getByBatchNo(String batchNo);

    List<TraceResponse> getByWorkOrderNo(String workOrderNo);

    TraceResponse getFullTraceByProductId(Long productId);

    /**
     * 预览某成品可自动推导带出的全套上下游单号（不强制落库，供前端选成品后一键填充表单）
     */
    TraceResponse previewAutoTraceByProductId(Long productId);

    void deleteTrace(Long traceId);

    // ==================== 业务事件自动织网钩子 ====================

    /**
     * 成品登记完成时自动挂接生产领料原料批次与初始追溯链
     */
    void syncOnProductCreated(FinishProduct product, Long pickId, String workOrderNo);

    /**
     * 成品质检完成时自动回写质检记录编号
     */
    void syncOnProductQc(Long productId, String qcNo);

    /**
     * 销售出库确认完成时自动更新成品状态并回写出库单号与客户名称
     */
    void syncOnOutboundConfirmed(OutboundDocument document, List<OutboundDetail> details);

    // ==================== 批次关系 ====================

    void addBatchRelationship(BatchRelationshipRequest request);

    List<TraceResponse.BatchRelationResponse> getByParentBatchNo(String parentBatchNo);

    List<TraceResponse.BatchRelationResponse> getByChildBatchNo(String childBatchNo);

    PageResult<TraceResponse.BatchRelationResponse> listBatchRelationships(String parentBatchNo, String childBatchNo, int page, int size);

    void deleteBatchRelationship(List<Long> ids);
}
