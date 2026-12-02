-- 阶段2 AI 能力表统一迁移（人脸特征、私有知识库 RAG、知识图谱同步任务）

CREATE TABLE IF NOT EXISTS face_feature (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id       BIGINT       NOT NULL COMMENT '所属用户 wms.user.user_id，所有按用户查询强制带此条件',
  feature       MEDIUMTEXT   NOT NULL COMMENT 'L2 归一化特征向量，逗号分隔 float 序列；仅服务端比对使用',
  note          VARCHAR(128) NOT NULL DEFAULT '' COMMENT '用户自定义备注，如「笔记本摄像头」',
  created_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_face_user (user_id),
  CONSTRAINT fk_face_user FOREIGN KEY (user_id) REFERENCES `user` (user_id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '人脸特征向量（不含原图）';

CREATE TABLE IF NOT EXISTS rag_document (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  owner_user_id  BIGINT       NOT NULL COMMENT '所属用户 wms.user.user_id，所有查询强制带此条件',
  filename       VARCHAR(255) NOT NULL COMMENT '原始文件名（已去掉路径）',
  file_type      VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '扩展名：txt/md/csv/json/log/xml/html/pdf/docx/xlsx 等',
  file_size      BIGINT       NOT NULL DEFAULT 0 COMMENT '原始文件字节数',
  content        LONGBLOB     NULL COMMENT '原始文件字节，仅通过下载接口按属主返回',
  text_content   LONGTEXT     NULL COMMENT '抽取出的纯文本，重新索引时直接使用',
  chunk_count    INT          NOT NULL DEFAULT 0 COMMENT '已入库的分块数',
  status         VARCHAR(20)  NOT NULL DEFAULT 'PROCESSING' COMMENT 'READY / NO_TEXT / UNSUPPORTED / ERROR / PROCESSING',
  error_msg      VARCHAR(500) NOT NULL DEFAULT '' COMMENT '解析或向量化失败原因',
  note           VARCHAR(255) NOT NULL DEFAULT '' COMMENT '用户备注',
  created_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_rag_doc_owner (owner_user_id),
  CONSTRAINT fk_rag_doc_user FOREIGN KEY (owner_user_id) REFERENCES `user` (user_id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '按用户隔离的私有知识库文档';

CREATE TABLE IF NOT EXISTS rag_chunk (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  doc_id         BIGINT       NOT NULL COMMENT '所属文档 rag_document.id',
  owner_user_id  BIGINT       NOT NULL COMMENT '冗余属主，检索时直接按此字段隔离',
  chunk_index    INT          NOT NULL COMMENT '分块序号，从 0 开始',
  content        TEXT         NOT NULL COMMENT '分块文本，拼接进提示词并作为引用来源',
  embedding      LONGTEXT     NOT NULL COMMENT 'L2 归一化向量，逗号分隔 float；不对外返回',
  created_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_rag_chunk_owner (owner_user_id),
  KEY idx_rag_chunk_doc (doc_id, owner_user_id),
  CONSTRAINT fk_rag_chunk_doc FOREIGN KEY (doc_id) REFERENCES rag_document (id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '文本分块与特征向量（内嵌向量库）';

CREATE TABLE IF NOT EXISTS rag_chat_message (
  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  owner_user_id  BIGINT       NOT NULL COMMENT '所属用户',
  session_id     VARCHAR(64)  NOT NULL COMMENT '会话 id，由前端生成并在同一会话内复用',
  role           VARCHAR(16)  NOT NULL COMMENT 'user / assistant',
  content        LONGTEXT     NULL COMMENT '问题或回答正文',
  sources        LONGTEXT     NULL COMMENT '引用来源 JSON 数组，仅 assistant 消息有值',
  created_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_rag_msg_owner_session (owner_user_id, session_id),
  CONSTRAINT fk_rag_msg_user FOREIGN KEY (owner_user_id) REFERENCES `user` (user_id) ON DELETE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '按用户隔离的 RAG 问答会话';

CREATE TABLE IF NOT EXISTS kg_sync_job (
    owner_user_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    requested_version BIGINT NOT NULL DEFAULT 1,
    synced_version BIGINT NOT NULL DEFAULT 0,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    synced_at TIMESTAMP NULL,
    last_error VARCHAR(200) NOT NULL DEFAULT '',
    PRIMARY KEY (owner_user_id, document_id),
    KEY idx_kg_sync_due (next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
