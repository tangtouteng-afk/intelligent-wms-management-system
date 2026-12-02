package com.wms.service;

import com.wms.dto.PurchaseOrderResponse;
import com.wms.dto.ReceiveItem;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.PurchaseOrderDetail;

import java.util.List;
import java.util.Map;

public interface PurchaseOrderService {

    // ========== 基础 CRUD ==========

    /** 创建采购订单（含明细） */
    Long createOrder(PurchaseOrder order, List<PurchaseOrderDetail> details);

    /** 修改采购订单（仅草稿状态可修改） */
    void updateOrder(PurchaseOrder order, List<PurchaseOrderDetail> details);

    /** 删除采购订单（仅草稿状态可删除，物理删除） */
    void deleteOrder(Long poId);

    /** 查询订单详情（含明细，返回数据库实体，内部业务使用） */
    PurchaseOrder getOrderDetail(Long poId);

    /** 分页查询（返回实体列表） */
    List<PurchaseOrder> listPage(Integer pageNum, Integer pageSize, String poNo, Long supplierId, String status);

    /** 统计数量 */
    int count(String poNo, Long supplierId, String status);

    /** 根据ID查询（仅头信息） */
    PurchaseOrder getById(Long poId);

    /**
     * 【前端查看详情专用】返回带供应商名称、物料名称的DTO
     * 仅用于页面弹窗查看，不参与业务修改、状态流转
     */
    PurchaseOrderResponse getOrderDetailForView(Long poId);


    // ========== 状态流转 ==========

    /** 提交审核（草稿 → 已提交） */
    void submitOrder(Long poId);

    /** 审核通过（已提交 → 已审核） */
    void approveOrder(Long poId);

    /** 审核驳回（已提交 → 已关闭） */
    void rejectOrder(Long poId, String reason);

    /** 取消订单（已提交/已审核 → 已取消） */
    void cancelOrder(Long poId, String reason);

    /** 关闭订单（全部收货后 → 已关闭） */
    void closeOrder(Long poId);


    // ========== 收货相关 ==========

    /** 收货确认（更新明细收货数量） */
    void receiveOrder(Long poId, List<ReceiveItem> receiveItems);

    /** 判断订单是否全部收齐 */
    boolean isAllReceived(Long poId);


    // ========== 关联功能 ==========

    /** 根据采购订单生成入库单（预留接口） */
    Long generateInboundFromPo(Long poId, Long storageId, Long operatorId);

    /** 统计各状态订单数量 */
    Map<String, Long> countByStatus();

    /** 根据供应商ID统计订单数量 */
    int countBySupplierId(Long supplierId);


}