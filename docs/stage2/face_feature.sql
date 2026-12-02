-- 阶段2 任务1：人脸特征表
-- 执行：mysql --default-character-set=utf8mb4 -h 127.0.0.1 -P 3306 -u root < docs/stage2/face_feature.sql
-- 隐私约定：本表只存特征向量，不存人脸原图、图片路径或图像字节。
--          前端接口 /api/face/records 不返回 feature 字段。

USE wms_ai;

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

-- 回滚用（需要清空时手动执行）：
-- DROP TABLE IF EXISTS face_feature;
