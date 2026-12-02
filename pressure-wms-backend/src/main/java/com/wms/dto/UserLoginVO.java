package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 登录响应VO
 */
@Data
public class UserLoginVO {

    private Long userId;

    private String username;

    private String realName;

    private String employeeNo;

    private Long deptId;

    private String phone;

    private String email;

    private Integer status;

    private LocalDateTime lastLoginTime;

    /** 角色编码列表 */
    private List<String> roles;

    /** 权限编码列表 */
    private List<String> permissions;
}
