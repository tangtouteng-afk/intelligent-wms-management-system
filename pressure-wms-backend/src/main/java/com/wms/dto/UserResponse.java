package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class UserResponse {

    private Long userId;

    private String username;

    private String realName;

    private String employeeNo;

    private Long deptId;

    private String deptName;

    private String phone;

    private String email;

    private Integer status;

    private String statusDesc;

    private LocalDateTime lastLoginTime;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;

    private List<String> roles;

    /** 用户关联的角色名称列表（用于前端展示） */
    private List<String> roleNames;

    /** 用户关联的角色ID列表（用于前端回填） */
    private List<Long> roleIds;
}