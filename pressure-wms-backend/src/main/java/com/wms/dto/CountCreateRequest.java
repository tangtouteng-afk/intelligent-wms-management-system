package com.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.wms.entity.InventoryCount;
import com.wms.entity.CountDetail;
import lombok.Data;
import java.util.List;

/** 新增和修改使用同一套单据头、明细结构；校验由业务入口执行。 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CountCreateRequest {
    private InventoryCount count;
    private List<CountDetail> details;
}
