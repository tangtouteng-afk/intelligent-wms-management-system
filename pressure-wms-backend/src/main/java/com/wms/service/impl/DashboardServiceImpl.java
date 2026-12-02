package com.wms.service.impl;

import com.wms.mapper.*;
import com.wms.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final PurchaseOrderMapper purchaseOrderMapper;
    private final InboundDocumentMapper inboundDocumentMapper;
    private final OutboundDocumentMapper outboundDocumentMapper;
    private final MaterialMapper materialMapper;
    private final PickApplicationMapper pickApplicationMapper;

    @Override
    public Map<String, Object> getStats() {
        Map<String, Object> result = new HashMap<>();

        // 1. 统计卡片数据
        result.put("totalOrders", purchaseOrderMapper.count(null, null, null));
        result.put("totalInbounds", inboundDocumentMapper.count(null, null, null, null));
        result.put("totalOutbounds", outboundDocumentMapper.countAll());
        result.put("totalMaterials", materialMapper.countAll());

        // 2. 近7天入库趋势（按日期分组）
        List<Map<String, Object>> inboundTrend = inboundDocumentMapper.countByDay(7);
        result.put("inboundTrend", inboundTrend);

        // 3. 物料类别分布
        List<Map<String, Object>> categoryDistribution = materialMapper.countByCategory();
        result.put("categoryDistribution", categoryDistribution);

        return result;
    }

    @Override
    public Map<String, Long> getTodoCounts() {
        Map<String, Long> result = new HashMap<>();
        // 待质检入库单（QC_PENDING）
        result.put("pendingQc", (long) inboundDocumentMapper.countByStatus("QC_PENDING"));
        // 待审核采购订单（SUBMITTED）
        result.put("pendingApprove", (long) purchaseOrderMapper.countByStatus("SUBMITTED"));
        // 待审批领料申请（SUBMITTED）
        result.put("pendingPick", (long) pickApplicationMapper.countByStatus("SUBMITTED"));
        return result;
    }
}
