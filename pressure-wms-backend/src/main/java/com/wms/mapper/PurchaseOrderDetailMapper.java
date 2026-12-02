package com.wms.mapper;

import com.wms.dto.PurchaseOrderResponse;
import com.wms.entity.PurchaseOrderDetail;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface PurchaseOrderDetailMapper {

    int insert(PurchaseOrderDetail record);

    int deleteById(Long id);

    int updateById(PurchaseOrderDetail record);

    PurchaseOrderDetail selectById(Long id);

    List<PurchaseOrderDetail> selectByPoId(@Param("poId") Long poId);

    List<PurchaseOrderDetail> selectByPoIdForUpdate(@Param("poId") Long poId);

    List<PurchaseOrderDetail> selectUnreceivedByPoId(@Param("poId") Long poId);

    /** 新增：查询明细并关联物料表，携带materialName，给前端详情使用 */
    List<PurchaseOrderResponse.DetailVO> selectByPoIdWithMaterialName(@Param("poId") Long poId);
}
