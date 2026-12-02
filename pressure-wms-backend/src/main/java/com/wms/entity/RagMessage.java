package com.wms.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 阶段2 任务2：按用户隔离的问答会话消息，sources 为引用来源 JSON。 */
@Data
public class RagMessage {

    private Long id;

    private Long ownerUserId;

    private String sessionId;

    /** user | assistant */
    private String role;

    private String content;

    private String sources;

    private LocalDateTime createdTime;
}
