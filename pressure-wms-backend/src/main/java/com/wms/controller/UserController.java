package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import com.wms.mapper.PermissionMapper;
import com.wms.entity.User;
import com.wms.entity.Role;
import com.wms.entity.Permission;
import com.wms.service.LoginRateLimitService;
import com.wms.service.UserService;
import com.wms.util.ShiroUtils;
import com.wms.dto.UserRequest;
import com.wms.dto.UserResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authc.AuthenticationException;
import org.apache.shiro.authc.IncorrectCredentialsException;
import org.apache.shiro.authc.LockedAccountException;
import org.apache.shiro.authc.UnknownAccountException;
import org.apache.shiro.authc.UsernamePasswordToken;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Log4j2
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserMapper userMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    // ---------- 创建用户 ----------
    @PostMapping("/create")
    @RequiresPermissions("basic:user:create")
    public Result<UserResponse> create(@Valid @RequestBody UserRequest request) {
        return Result.success(userService.create(request));
    }

    @GetMapping("/{id:\\d+}")
    @RequiresPermissions("basic:user:list")
    public Result<UserResponse> getById(@PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    @GetMapping("/username/{username}")
    @RequiresPermissions("basic:user:list")
    public Result<UserResponse> getByUsername(@PathVariable String username) {
        return Result.success(userService.getByUsername(username));
    }

    // ---------- 分页列表查询 ----------
    @GetMapping("/page")
    @RequiresPermissions("basic:user:list")
    public Result<PageResult<UserResponse>> page(@RequestParam(defaultValue = "1") Integer pageNum,
                                                  @RequestParam(defaultValue = "10") Integer pageSize,
                                                  @RequestParam(required = false) String keyword) {
        return Result.success(userService.page(pageNum, pageSize, keyword));
    }

    // ---------- 编辑用户 ----------
    @PutMapping("/update")
    @RequiresPermissions("basic:user:update")
    public Result<Boolean> update(@Valid @RequestBody UserRequest request) {
        return Result.success(userService.update(request));
    }

    // ---------- 启用/禁用账号状态 ----------
    @PutMapping("/{id:\\d+}/status")
    @RequiresPermissions("basic:user:update")
    public Result<Boolean> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        return Result.success(userService.updateStatus(id, status));
    }

    // ---------- 单条删除用户 ----------
    @DeleteMapping("/{id:\\d+}")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(userService.delete(id));
    }

    // ---------- 批量删除用户 ----------
    @DeleteMapping("/batch")
    @RequiresPermissions("basic:user:delete")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(userService.deleteBatch(ids));
    }

    @Autowired(required = false)
    private LoginRateLimitService loginRateLimitService;

    // ---------- Shiro 账号登录（公开） ----------
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> loginData) {
        String username = loginData.get("username");
        String password = loginData.get("password");
        if (loginRateLimitService != null) {
            long remainSec = loginRateLimitService.getRemainingLockSeconds(username);
            if (remainSec > 0) {
                return Result.error(429, "登录失败次数过多，请 " + remainSec + " 秒后再试");
            }
        }
        try {
            Subject subject = SecurityUtils.getSubject();
            UsernamePasswordToken token = new UsernamePasswordToken(username, password);
            subject.login(token);

            User user = userMapper.selectByUsername(username);
            if (user == null) {
                log.warn("登录校验通过但用户记录缺失: username={}", username);
                return Result.error("用户不存在");
            }

            if (loginRateLimitService != null) {
                loginRateLimitService.clearFailures(username);
            }

            String sessionId = subject.getSession().getId().toString();
            Map<String, Object> result = new HashMap<>();
            result.put("token", sessionId);
            result.put("userId", user.getUserId());
            result.put("username", user.getUsername());
            result.put("realName", user.getRealName());

            userService.updateLastLoginTime(user.getUserId());
            log.info("用户登录成功: userId={}, username={}", user.getUserId(), user.getUsername());
            return Result.success("登录成功", result);
        } catch (UnknownAccountException e) {
            if (loginRateLimitService != null) {
                loginRateLimitService.recordFailure(username);
            }
            log.warn("登录失败-用户不存在: username={}", username);
            return Result.error("用户名不存在");
        } catch (IncorrectCredentialsException e) {
            if (loginRateLimitService != null) {
                loginRateLimitService.recordFailure(username);
            }
            log.warn("登录失败-密码错误: username={}", username);
            return Result.error("密码错误");
        } catch (LockedAccountException e) {
            log.warn("登录失败-账号已禁用: username={}", username);
            return Result.error("账号已被禁用");
        } catch (AuthenticationException e) {
            if (loginRateLimitService != null) {
                loginRateLimitService.recordFailure(username);
            }
            log.warn("登录失败-认证异常: username={}, reason={}", username, e.getMessage());
            return Result.error("登录失败：" + e.getMessage());
        } catch (Exception e) {
            log.error("登录过程发生系统异常: username={}", username, e);
            return Result.error("系统异常，请稍后重试");
        }
    }

    // ---------- 退出登录（公开） ----------
    @PostMapping("/logout")
    public Result<Void> logout() {
        Subject subject = SecurityUtils.getSubject();
        if (subject.isAuthenticated()) {
            subject.logout();
        }
        return Result.success("登出成功", null);
    }

    /**
     * 个人中心自助修改密码（仅允许修改当前登录用户本人密码）
     */
    @PutMapping("/self/password")
    public Result<String> selfResetPwd(@RequestBody Map<String, String> dto) {
        User currentUser = ShiroUtils.getCurrentUser();
        Long userId = currentUser != null ? currentUser.getUserId()
                : (dto.get("userId") != null ? Long.valueOf(dto.get("userId")) : null);
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        String oldPwd = dto.get("oldPassword");
        String newPwd = dto.get("newPassword");
        boolean flag = userService.updateSelfPassword(userId, oldPwd, newPwd);
        if (flag) {
            return Result.success("修改成功");
        } else {
            return Result.error("原密码错误");
        }
    }

    /**
     * 个人中心自助修改基础资料（仅允许修改当前登录用户本人的姓名、手机号、邮箱，不触碰角色与部门）
     */
    @PutMapping("/self/profile")
    public Result<Boolean> updateSelfProfile(@RequestBody Map<String, String> dto) {
        User currentUser = ShiroUtils.getCurrentUser();
        if (currentUser == null) {
            return Result.error(401, "请先登录");
        }
        User latest = userMapper.selectById(currentUser.getUserId());
        if (latest == null) {
            return Result.error("用户不存在");
        }
        if (dto.containsKey("realName") && dto.get("realName") != null && !dto.get("realName").trim().isEmpty()) {
            latest.setRealName(dto.get("realName").trim());
        }
        if (dto.containsKey("phone")) {
            latest.setPhone(dto.get("phone"));
        }
        if (dto.containsKey("email")) {
            latest.setEmail(dto.get("email"));
        }
        boolean ok = userMapper.update(latest) > 0;
        if (ok) {
            currentUser.setRealName(latest.getRealName());
            currentUser.setPhone(latest.getPhone());
            currentUser.setEmail(latest.getEmail());
        }
        return Result.success(ok);
    }

    @GetMapping("/info")
    public Result<Map<String, Object>> getInfo() {
        User currentUser = ShiroUtils.getCurrentUser();
        if (currentUser == null) {
            return Result.error("请先登录");
        }

        List<Role> roles = roleMapper.selectByUserId(currentUser.getUserId());
        List<String> roleCodes = roles.stream()
                .map(Role::getRoleCode)
                .collect(Collectors.toList());

        // 查询权限
        List<Permission> permissions = permissionMapper.selectByUserId(currentUser.getUserId());
        List<String> permCodes = permissions.stream()
                .map(Permission::getPermCode)
                .collect(Collectors.toList());

        Map<String, Object> data = new HashMap<>();
        data.put("userId", currentUser.getUserId());
        data.put("username", currentUser.getUsername());
        data.put("realName", currentUser.getRealName());
        data.put("deptId", currentUser.getDeptId());
        data.put("roles", roleCodes);
        data.put("permissions", permCodes);
        data.put("name", currentUser.getRealName());
        data.put("avatar", "https://wpimg.wallstcn.com/f778738c-e4f8-4870-b5c4-0b3ac4afe.gif");

        return Result.success(data);
    }

    /**
     * 查询启用状态的仓库管理员列表（供物料管理配置分管负责人下拉使用）
     */
    @GetMapping("/warehouse-admins")
    @RequiresPermissions("basic:material:list")
    public Result<List<Map<String, Object>>> listWarehouseAdmins() {
        List<User> admins = userMapper.selectActiveByRoleCode("storekeeper");
        List<Map<String, Object>> result = admins.stream().map(u -> {
            Map<String, Object> item = new HashMap<>();
            item.put("userId", u.getUserId());
            item.put("username", u.getUsername());
            item.put("realName", u.getRealName());
            item.put("employeeNo", u.getEmployeeNo());
            item.put("deptName", u.getDeptName());
            return item;
        }).collect(Collectors.toList());
        return Result.success(result);
    }

    @GetMapping("/profile")
    public Result<UserResponse> getUserProfile() {
        User currentUser = ShiroUtils.getCurrentUser();
        if (currentUser == null) {
            return Result.error("请先登录");
        }
        UserResponse response = userService.getById(currentUser.getUserId());
        
        // 加上角色信息
        List<Role> roles = roleMapper.selectByUserId(currentUser.getUserId());
        List<String> roleCodes = roles.stream()
                .map(Role::getRoleCode)
                .collect(Collectors.toList());
        response.setRoles(roleCodes);
        
        return Result.success(response);
    }
}
