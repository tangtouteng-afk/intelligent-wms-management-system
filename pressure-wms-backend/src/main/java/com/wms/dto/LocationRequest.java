package com.wms.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class LocationRequest {

    private Long locationId;

    @NotNull(message = "所属仓库不能为空")
    private Long storageId;

    @NotBlank(message = "库位编码不能为空")
    @Size(max = 20, message = "库位编码最多20个字符")
    private String locationCode;

    @NotBlank(message = "库位名称不能为空")
    @Size(max = 50, message = "库位名称最多50个字符")
    private String locationName;

    private Integer isOccupied;

    private Integer status;
}
