package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.MaterialRequest;
import com.wms.dto.MaterialResponse;
import com.wms.entity.Material;
import com.wms.entity.Role;
import com.wms.entity.User;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.MaterialService;
import com.wms.util.IdGenerator;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Log4j2
@Service
public class MaterialServiceImpl implements MaterialService {

    private final MaterialMapper materialMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    public MaterialServiceImpl(MaterialMapper materialMapper,
                               BasicDataCacheService basicDataCacheService) {
        this(materialMapper, basicDataCacheService, null, null);
    }

    @Autowired
    public MaterialServiceImpl(MaterialMapper materialMapper,
                               BasicDataCacheService basicDataCacheService,
                               @Autowired(required = false) UserMapper userMapper,
                               @Autowired(required = false) RoleMapper roleMapper) {
        this.materialMapper = materialMapper;
        this.basicDataCacheService = basicDataCacheService;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MaterialResponse create(MaterialRequest request) {
        if (request.getMaterialCode() == null || request.getMaterialCode().trim().isEmpty()) {
            request.setMaterialCode(IdGenerator.generateMaterialCode());
        } else {
            request.setMaterialCode(request.getMaterialCode().trim());
        }
        log.info("创建物料，编码：{}", request.getMaterialCode());

        if (materialMapper.selectByCode(request.getMaterialCode()) != null) {
            throw new BusinessException("物料编码已存在");
        }
        validateManagerIfPresent(request.getManagerId());

        Material entity = new Material();
        BeanUtils.copyProperties(request, entity);
        if (entity.getIsBatchManaged() == null) {
            entity.setIsBatchManaged(1);
        }
        if (entity.getCategory() == null || entity.getCategory().trim().isEmpty()) {
            entity.setCategory("原材料");
        }
        entity.setStatus(1);

        materialMapper.insert(entity);
        basicDataCacheService.evictMaterial(entity.getMaterialId());

        return assembleResponses(Collections.singletonList(entity)).get(0);
    }

    @Override
    public MaterialResponse getById(Long id) {
        Material entity = basicDataCacheService.getMaterial(id);
        if (entity == null) {
            throw new BusinessException("物料不存在");
        }
        return assembleResponses(Collections.singletonList(entity)).get(0);
    }

    @Override
    public PageResult<MaterialResponse> page(Integer pageNum, Integer pageSize, String keyword, String category) {
        int safePage = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int safeSize = pageSize == null || pageSize < 1 ? 10 : pageSize;
        int offset = (safePage - 1) * safeSize;
        String cleanKeyword = keyword == null ? null : keyword.trim();

        List<Material> list = materialMapper.selectPage(offset, safeSize, cleanKeyword, category);
        Long total = materialMapper.count(cleanKeyword, category);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total == null ? 0L : total, Collections.emptyList(), safePage, safeSize);
        }

        return PageResult.of(total == null ? 0L : total, assembleResponses(list), safePage, safeSize);
    }

    @Override
    public List<MaterialResponse> listAll() {
        List<Material> list = materialMapper.selectAll();
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return assembleResponses(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(MaterialRequest request) {
        log.info("更新物料，ID：{}", request.getMaterialId());

        if (request.getMaterialId() == null) {
            throw new BusinessException("物料ID不能为空");
        }

        Material entity = materialMapper.selectById(request.getMaterialId());
        if (entity == null) {
            throw new BusinessException("物料不存在");
        }
        validateManagerIfPresent(request.getManagerId());

        BeanUtils.copyProperties(request, entity);
        boolean updated = materialMapper.update(entity) > 0;
        if (updated) {
            basicDataCacheService.evictMaterial(entity.getMaterialId());
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStatus(Long id, Integer status) {
        Material entity = materialMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("物料不存在");
        }
        boolean updated = materialMapper.updateStatus(id, status) > 0;
        if (updated) {
            basicDataCacheService.evictMaterial(id);
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        Material entity = materialMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("物料不存在");
        }
        boolean deleted = materialMapper.deleteById(id) > 0;
        if (deleted) {
            basicDataCacheService.evictMaterial(id);
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的物料");
        }
        boolean deleted = materialMapper.deleteBatch(ids) > 0;
        if (deleted) {
            basicDataCacheService.evictMaterials(ids);
        }
        return deleted;
    }

    private void validateManagerIfPresent(Long managerId) {
        if (managerId == null || userMapper == null) {
            return;
        }
        User manager = userMapper.selectById(managerId);
        if (manager == null || manager.getStatus() == null || manager.getStatus() != 1) {
            throw new BusinessException("指定的分管仓库管理员不存在或已禁用");
        }
        if (roleMapper != null) {
            List<Role> roles = roleMapper.selectByUserId(managerId);
            boolean isWarehouseManager = roles != null && roles.stream()
                    .anyMatch(r -> "storekeeper".equals(r.getRoleCode()) || "warehouse_admin".equals(r.getRoleCode()) || "admin".equals(r.getRoleCode()));
            if (!isWarehouseManager) {
                throw new BusinessException("分管负责人必须具有【仓库管理员】角色");
            }
        }
    }

    private List<MaterialResponse> assembleResponses(List<Material> list) {
        Map<Long, String> managerNameMap = new HashMap<>();
        if (userMapper != null) {
            Set<Long> managerIds = list.stream()
                    .map(Material::getManagerId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (!managerIds.isEmpty()) {
                List<User> users = userMapper.selectByIds(managerIds);
                if (users != null) {
                    for (User u : users) {
                        if (u != null && u.getUserId() != null) {
                            managerNameMap.put(u.getUserId(), u.getRealName() != null ? u.getRealName() : u.getUsername());
                        }
                    }
                }
            }
        }

        return list.stream().map(entity -> {
            MaterialResponse response = new MaterialResponse();
            BeanUtils.copyProperties(entity, response);
            if (entity.getManagerId() != null) {
                response.setManagerName(managerNameMap.get(entity.getManagerId()));
            }
            return response;
        }).collect(Collectors.toList());
    }
}
