package com.wms.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 阶段2 任务2：文本分块及其向量（内嵌向量库的存储单元）。
 * filename 只在 join 查询里填充，不是 rag_chunk 表字段。
 */
@Data
public class RagChunk {

    private Long id;

    private Long docId;

    private Long ownerUserId;

    private Integer chunkIndex;

    private String content;

    /** 逗号分隔的归一化 float 序列，不对外返回 */
    private String embedding;

    /** join rag_document 得到的冗余字段，用于展示引用来源 */
    private String filename;

    private LocalDateTime createdTime;
}
