package com.wms.dto;

import lombok.Data;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class StorageRequest {

    private Long storageId;

    @NotNull(message = "所属库房不能为空")
    private Long warehouseId;

    @NotBlank(message = "仓库编码不能为空")
    @Size(max = 20, message = "仓库编码最多20个字符")
    private String storageCode;

    @NotBlank(message = "仓库名称不能为空")
    @Size(max = 50, message = "仓库名称最多50个字符")
    private String storageName;

    @NotBlank(message = "仓库类型不能为空")
    private String storageType;

    private Integer status;
}
