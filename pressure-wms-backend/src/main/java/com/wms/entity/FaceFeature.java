package com.wms.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 人脸特征记录。
 *
 * <p><b>隐私约定</b>：只保存特征向量，绝不保存人脸原图、图片路径或图像字节。
 * feature 字段仅用于服务端比对，不通过任何接口返回给前端。</p>
 */
@Data
public class FaceFeature {

    private Long id;

    /** 所属用户（wms.user.user_id），所有查询强制按此字段隔离 */
    private Long userId;

    /** 归一化特征向量，逗号分隔的 float 序列 */
    private String feature;

    /** 用户自定义备注，如「笔记本摄像头」 */
    private String note;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}
