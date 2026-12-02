package com.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.DecimalMin;
import javax.validation.groups.Default;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PurchaseOrderCreateRequest {

    // 更新时才要求订单ID。
    @NotNull(groups = Update.class, message = "po_id 不能为空")
    private Long poId;

    // 规范入参校验字段
    @NotNull(message = "供应商ID不能为空")
    private Long supplierId;
    private String erpPoNo;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;

    @Valid
    @NotEmpty(message = "采购明细不能为空")
    private List<@NotNull(message = "采购明细项不能为空") DetailDTO> detailList;

    @Data
    public static class DetailDTO {
        @NotNull(message = "物料ID不能为空")
        private Long materialId;
        @NotNull(message = "采购数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "采购数量必须大于0")
        private BigDecimal quantity;
        @NotNull(message = "采购单价不能为空")
        @DecimalMin(value = "0", message = "采购单价不能小于0")
        private BigDecimal unitPrice;
        private LocalDate expectedDeliveryDate;
    }

    // 定义更新分组接口
    public interface Update extends Default {}
}
