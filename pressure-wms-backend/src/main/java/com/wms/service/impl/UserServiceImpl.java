package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.config.MyShiroRealm;
import com.wms.dto.UserRequest;
import com.wms.dto.UserResponse;
import com.wms.entity.Role;
import com.wms.entity.User;
import com.wms.entity.UserRole;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import com.wms.mapper.UserRoleMapper;
import com.wms.service.UserService;
import com.wms.util.PasswordUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Log4j2
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;

    @Autowired(required = false)
    private MyShiroRealm shiroRealm;

    private void evictUserAuthzCache(Long userId) {
        if (shiroRealm != null && userId != null) {
            shiroRealm.evictAuthorizationCache(userId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserResponse create(UserRequest request) {
        log.info("创建用户，用户名：{}", request.getUsername());

        if (userMapper.selectByUsername(request.getUsername()) != null) {
            throw new BusinessException("用户名已存在");
        }
        if (userMapper.selectByEmployeeNo(request.getEmployeeNo()) != null) {
            throw new BusinessException("工号已存在");
        }

        User entity = new User();
        BeanUtils.copyProperties(request, entity);

        String rawPassword = request.getPassword() != null && !request.getPassword().isEmpty()
                ? request.getPassword()
                : "123456";
        entity.setPassword(PasswordUtils.encode(rawPassword));
        entity.setStatus(1);
        userMapper.insert(entity);

        if (request.getRoleIds() != null && !request.getRoleIds().isEmpty()) {
            for (Long roleId : request.getRoleIds()) {
                UserRole ur = new UserRole();
                ur.setUserId(entity.getUserId());
                ur.setRoleId(roleId);
                userRoleMapper.insert(ur);
            }
        }

        UserResponse response = new UserResponse();
        BeanUtils.copyProperties(entity, response);
        fillSingleUserRoles(response);
        return response;
    }

    @Override
    public List<UserResponse> listAll() {
        List<User> list = userMapper.selectAll();
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        List<UserResponse> responses = list.stream().map(entity -> {
            UserResponse response = new UserResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
        fillBatchUserRoles(responses);
        return responses;
    }

    @Override
    public UserResponse getById(Long id) {
        User entity = userMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("用户不存在");
        }
        UserResponse response = new UserResponse();
        BeanUtils.copyProperties(entity, response);
        fillSingleUserRoles(response);
        return response;
    }

    @Override
    public UserResponse getByUsername(String username) {
        User entity = userMapper.selectByUsername(username);
        if (entity == null) {
            throw new BusinessException("用户不存在");
        }
        UserResponse response = new UserResponse();
        BeanUtils.copyProperties(entity, response);
        fillSingleUserRoles(response);
        return response;
    }

    @Override
    public PageResult<UserResponse> page(Integer pageNum, Integer pageSize, String keyword) {
        int safePage = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int safeSize = pageSize == null || pageSize < 1 ? 10 : pageSize;
        int offset = (safePage - 1) * safeSize;

        List<User> list = userMapper.selectPage(offset, safeSize, keyword);
        Long total = userMapper.count(keyword);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total == null ? 0L : total, Collections.emptyList(), safePage, safeSize);
        }

        List<UserResponse> responses = list.stream().map(entity -> {
            UserResponse response = new UserResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
        fillBatchUserRoles(responses);

        return PageResult.of(total == null ? 0L : total, responses, safePage, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(UserRequest request) {
        log.info("更新用户，ID：{}", request.getUserId());

        if (request.getUserId() == null) {
            throw new BusinessException("用户ID不能为空");
        }

        User entity = userMapper.selectById(request.getUserId());
        if (entity == null) {
            throw new BusinessException("用户不存在");
        }

        if (!entity.getUsername().equals(request.getUsername())) {
            User checkUser = userMapper.selectByUsername(request.getUsername());
            if (checkUser != null) {
                throw new BusinessException("用户名已被占用");
            }
        }

        String originalPassword = entity.getPassword();
        BeanUtils.copyProperties(request, entity);
        entity.setPassword(originalPassword);
        userMapper.update(entity);

        userRoleMapper.deleteByUserId(request.getUserId());
        if (request.getRoleIds() != null && !request.getRoleIds().isEmpty()) {
            for (Long roleId : request.getRoleIds()) {
                UserRole ur = new UserRole();
                ur.setUserId(request.getUserId());
                ur.setRoleId(roleId);
                userRoleMapper.insert(ur);
            }
        }

        evictUserAuthzCache(request.getUserId());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStatus(Long id, Integer status) {
        User entity = userMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("用户不存在");
        }
        entity.setStatus(status);
        boolean updated = userMapper.update(entity) > 0;
        if (updated) {
            evictUserAuthzCache(id);
        }
        return updated;
    }

    @Override
    public UserResponse login(String username, String password) {
        log.info("用户登录：{}", username);

        User entity = userMapper.selectByUsername(username);
        if (entity == null || !PasswordUtils.matches(password, entity.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }

        if (entity.getStatus() == null || entity.getStatus() != 1) {
            throw new BusinessException("账号已被禁用，请联系管理员");
        }

        if (PasswordUtils.needsUpgrade(entity.getPassword())) {
            String upgraded = PasswordUtils.encode(password);
            userMapper.updatePasswordById(entity.getUserId(), upgraded);
            entity.setPassword(upgraded);
        }
        userMapper.updateLastLoginTime(entity.getUserId());

        UserResponse response = new UserResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        log.info("软删除（禁用）用户，ID：{}", id);
        boolean deleted = userMapper.deleteById(id) > 0;
        if (deleted) {
            evictUserAuthzCache(id);
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        log.info("批量软删除（禁用）用户，ID列表：{}", ids);
        boolean deleted = userMapper.deleteBatch(ids) > 0;
        if (deleted && ids != null) {
            for (Long id : ids) {
                evictUserAuthzCache(id);
            }
        }
        return deleted;
    }

    @Override
    public void logout(String token) {
        log.info("用户登出");
    }

    @Override
    public void updateLastLoginTime(Long userId) {
        userMapper.updateLastLoginTime(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateSelfPassword(Long userId, String oldPwd, String newPwd) {
        log.info("用户自助修改密码，userId={}", userId);

        User entity = userMapper.selectById(userId);
        if (entity == null) {
            throw new BusinessException("用户不存在");
        }

        if (!PasswordUtils.matches(oldPwd, entity.getPassword())) {
            throw new BusinessException("原密码错误");
        }

        if (newPwd == null || newPwd.trim().isEmpty()) {
            throw new BusinessException("新密码不能为空");
        }

        String encodedNewPwd = PasswordUtils.encode(newPwd);
        int rows = userMapper.updatePasswordById(userId, encodedNewPwd);

        log.info("用户密码修改成功（已采用 PBKDF2 加盐存储），userId={}", userId);
        return rows > 0;
    }

    private void fillSingleUserRoles(UserResponse response) {
        List<Role> roles = roleMapper.selectByUserId(response.getUserId());
        if (roles == null) {
            roles = Collections.emptyList();
        }
        response.setRoleIds(roles.stream().map(Role::getRoleId).collect(Collectors.toList()));
        response.setRoles(roles.stream().map(Role::getRoleCode).collect(Collectors.toList()));
        response.setRoleNames(roles.stream().map(Role::getRoleName).collect(Collectors.toList()));
    }

    /**
     * 批量一次性加载多用户的角色列表，消除分页/列表循环 N+1 SQL
     */
    private void fillBatchUserRoles(List<UserResponse> responses) {
        Set<Long> userIds = responses.stream()
                .map(UserResponse::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return;
        }

        Map<Long, List<Long>> roleIdsMap = new HashMap<>();
        Map<Long, List<String>> roleCodesMap = new HashMap<>();
        Map<Long, List<String>> roleNamesMap = new HashMap<>();

        List<Map<String, Object>> rows = roleMapper.selectRolesByUserIds(userIds);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object uidObj = row.get("userId");
                Object ridObj = row.get("roleId");
                if (!(uidObj instanceof Number) || !(ridObj instanceof Number)) {
                    continue;
                }
                Long uid = ((Number) uidObj).longValue();
                Long rid = ((Number) ridObj).longValue();
                String code = row.get("roleCode") == null ? null : row.get("roleCode").toString();
                String name = row.get("roleName") == null ? null : row.get("roleName").toString();

                roleIdsMap.computeIfAbsent(uid, k -> new ArrayList<>()).add(rid);
                if (code != null) {
                    roleCodesMap.computeIfAbsent(uid, k -> new ArrayList<>()).add(code);
                }
                if (name != null) {
                    roleNamesMap.computeIfAbsent(uid, k -> new ArrayList<>()).add(name);
                }
            }
        }

        for (UserResponse resp : responses) {
            Long uid = resp.getUserId();
            resp.setRoleIds(roleIdsMap.getOrDefault(uid, Collections.emptyList()));
            resp.setRoles(roleCodesMap.getOrDefault(uid, Collections.emptyList()));
            resp.setRoleNames(roleNamesMap.getOrDefault(uid, Collections.emptyList()));
        }
    }
}
