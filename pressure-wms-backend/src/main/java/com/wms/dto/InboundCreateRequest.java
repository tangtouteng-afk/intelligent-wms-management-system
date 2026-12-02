package com.wms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.wms.entity.InboundDocument;
import com.wms.entity.InboundDetail;
import lombok.Data;
import java.util.List;

/** 新增和修改使用同一套单据头、明细结构；校验由业务入口执行。 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class InboundCreateRequest {
    private InboundDocument document;
    private List<InboundDetail> details;
}
