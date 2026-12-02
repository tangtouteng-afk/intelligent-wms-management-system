package com.wms.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 阶段2 任务2：私有知识库文档。
 *
 * <p>按 owner_user_id 严格隔离：所有查询、下载、更新、删除都带该条件。
 * content 存原始文件字节以支持下载；text_content 存抽取出的文本，供重新索引使用；
 * 原始文件不落盘、不写日志、不跨用户共享。</p>
 */
@Data
public class RagDocument {

    private Long id;

    private long revision;

    private Long ownerUserId;

    private String filename;

    /** 数据库里这些列是 NOT NULL，实体给默认值避免插入/更新时显式写入 null */
    private String fileType = "";

    private Long fileSize = 0L;

    private Integer chunkCount = 0;

    private String status = "PROCESSING";

    private String errorMsg = "";

    private String note = "";

    /** 原始文件字节，仅通过 /api/rag/download 按用户身份返回 */
    private byte[] content;

    /** 抽取后的纯文本，重新向量化时无需重新解析文件 */
    private String textContent;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}
