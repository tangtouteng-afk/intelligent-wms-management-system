package com.wms.service;

import com.wms.entity.InboundDocument;
import com.wms.entity.InboundDetail;

import java.util.List;
import java.util.Map;

public interface InboundService {

    // ==================== 基础 CRUD ====================

    Long createInbound(InboundDocument document, List<InboundDetail> details);

    void updateInbound(InboundDocument document, List<InboundDetail> details);

    void deleteInbound(Long inboundId);

    InboundDocument getInboundDetail(Long inboundId);

    List<InboundDocument> listPage(Integer pageNum, Integer pageSize, String inboundNo,
                                    String status, String inboundType, Long storageId);

    int count(String inboundNo, String status, String inboundType, Long storageId);

    // ==================== 作废/撤销 ====================

    void cancelInbound(Long inboundId, String reason);

    // ==================== 质检相关 ====================

    void submitQc(Long inboundId);

    void executeQc(Long inboundId, List<com.wms.dto.QcRequest> qcResults);

    boolean isAllQcPassed(Long inboundId);

    // ==================== 入库上架 ====================

    void storeInbound(Long inboundId, Long operatorId);

    void directStore(Long inboundId, Long operatorId);

    // ==================== 关联功能 ====================

    List<InboundDocument> getByPoId(Long poId);

    Map<String, Long> countByStatus();

    int countByStorageId(Long storageId);
}
