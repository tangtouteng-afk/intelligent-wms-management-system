package com.wms.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.List;

@Data
public class UserRequest {

    private Long userId;

    @NotBlank(message = "用户名不能为空")
    private String username;

    private String password;

    @NotBlank(message = "真实姓名不能为空")
    private String realName;

    @NotBlank(message = "工号不能为空")
    private String employeeNo;

    @NotNull(message = "部门ID不能为空")
    private Long deptId;

    private String phone;

    private String email;

    private Integer status;

    /** 用户关联的角色ID列表 */
    private List<Long> roleIds;
}