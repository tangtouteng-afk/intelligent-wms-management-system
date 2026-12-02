package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.UserRequest;
import com.wms.dto.UserResponse;

import java.util.List;

public interface UserService {

    // ---------- 用户管理 ----------
    UserResponse create(UserRequest request);

    List<UserResponse> listAll();

    UserResponse getById(Long id);

    UserResponse getByUsername(String username);

    PageResult<UserResponse> page(Integer pageNum, Integer pageSize, String keyword);

    boolean update(UserRequest request);

    boolean updateStatus(Long id, Integer status);

    UserResponse login(String username, String password);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);

    void logout(String token);

    void updateLastLoginTime(Long userId);
    /**
     * 个人中心自助修改密码（校验原密码）
     * @param userId 用户ID
     * @param oldPwd 旧密码
     * @param newPwd 新密码
     * @return true修改成功，false原密码错误
     */
    boolean updateSelfPassword(Long userId, String oldPwd, String newPwd);
}