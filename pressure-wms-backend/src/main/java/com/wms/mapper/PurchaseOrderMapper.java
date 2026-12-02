package com.wms.mapper;

import com.wms.dto.PurchaseOrderResponse;
import com.wms.entity.PurchaseOrder;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface PurchaseOrderMapper {

    int insert(PurchaseOrder record);

    int deleteById(Long id);

    int updateById(PurchaseOrder record);

    // 业务内部使用，返回数据库实体
    PurchaseOrder selectById(Long id);

    PurchaseOrder selectByIdForUpdate(@Param("id") Long id);

    // 前端详情专用，左联供应商，返回DTO带supplierName
    PurchaseOrderResponse selectByIdDto(Long id);

    // 分页查询 业务原版
    List<PurchaseOrder> selectPage(
            @Param("offset") Integer offset,
            @Param("pageSize") Integer pageSize,
            @Param("poNo") String poNo,
            @Param("supplierId") Long supplierId,
            @Param("status") String status
    );

    int count(
            @Param("poNo") String poNo,
            @Param("supplierId") Long supplierId,
            @Param("status") String status
    );

    List<PurchaseOrder> selectAll();

    /**
         * 根据状态统计采购订单数量
         */
        int countByStatus(@Param("status") String status);

    int countBySupplierId(@Param("supplierId") Long supplierId);
}
