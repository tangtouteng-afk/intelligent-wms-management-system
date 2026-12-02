package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class User extends BaseEntity {

    private Long userId;

    private String username;

    private String password;

    private String realName;

    private String employeeNo;

    private Long deptId;

    private String deptName;

    private String phone;

    private String email;

    /** 0-禁用，1-启用 */
    private Integer status;

    private LocalDateTime lastLoginTime;
}