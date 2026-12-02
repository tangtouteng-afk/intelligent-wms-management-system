package com.wms.service.impl;

import com.wms.entity.PurchaseOrderDetail;
import com.wms.mapper.PurchaseOrderDetailMapper;
import com.wms.service.PurchaseOrderDetailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PurchaseOrderDetailServiceImpl implements PurchaseOrderDetailService {

    private final PurchaseOrderDetailMapper detailMapper;

    @Override
    public int save(PurchaseOrderDetail detail) {
        return detailMapper.insert(detail);
    }

    @Override
    public int saveBatch(List<PurchaseOrderDetail> details) {
        int count = 0;
        for (PurchaseOrderDetail detail : details) {
            count += detailMapper.insert(detail);
        }
        return count;
    }

    @Override
    public List<PurchaseOrderDetail> getByPoId(Long poId) {
        return detailMapper.selectByPoId(poId);
    }

    @Override
    public List<PurchaseOrderDetail> getUnreceivedByPoId(Long poId) {
        return detailMapper.selectUnreceivedByPoId(poId);
    }
    
    
}