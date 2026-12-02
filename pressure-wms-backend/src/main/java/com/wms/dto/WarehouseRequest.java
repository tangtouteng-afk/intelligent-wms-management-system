package com.wms.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class WarehouseRequest {

    private Long warehouseId;

    @NotNull(message = "所属企业不能为空")
    private Long companyId;

    @NotBlank(message = "库房编码不能为空")
    @Size(max = 20, message = "库房编码最多20个字符")
    private String warehouseCode;

    @NotBlank(message = "库房名称不能为空")
    @Size(max = 50, message = "库房名称最多50个字符")
    private String warehouseName;

    private String address;

    private String manager;

    private Integer status;
}
