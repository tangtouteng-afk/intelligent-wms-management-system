package com.wms.service;

import com.wms.entity.PurchaseOrderDetail;

import java.util.List;

public interface PurchaseOrderDetailService {

    int save(PurchaseOrderDetail detail);

    int saveBatch(List<PurchaseOrderDetail> details);

    List<PurchaseOrderDetail> getByPoId(Long poId);

    List<PurchaseOrderDetail> getUnreceivedByPoId(Long poId);
}