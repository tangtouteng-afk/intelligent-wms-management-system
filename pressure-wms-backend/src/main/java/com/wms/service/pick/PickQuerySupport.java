package com.wms.service.pick;

import lombok.RequiredArgsConstructor;

import com.wms.common.PageResult;
import com.wms.entity.Material;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDocument;
import com.wms.entity.Storage;
import com.wms.entity.User;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.BasicDataCacheService;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 领料列表查询和关联展示字段组装，不执行库存或审批写入。 */
@RequiredArgsConstructor
public final class PickQuerySupport {
    private final PickApplicationMapper applicationMapper;
    private final PickDocumentMapper documentMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final MaterialMapper materialMapper;
    private final UserMapper userMapper;

    public PageResult<PickApplication> listApplications(PickApplication application, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, size);
        int offset = (safePage - 1) * safeSize;

        long total = applicationMapper.count(application);
        if (total <= 0) {
            return PageResult.of(0L, Collections.emptyList(), safePage, safeSize);
        }
        List<PickApplication> rows = applicationMapper.selectPage(application, offset, safeSize);
        if (rows == null || rows.isEmpty()) {
            return PageResult.of(total, Collections.emptyList(), safePage, safeSize);
        }
        enrichApplications(rows);
        return PageResult.of(total, rows, safePage, safeSize);
    }

    public PickApplication getApplicationById(Long applicationId) {
        PickApplication app = applicationMapper.selectById(applicationId);
        if (app != null) {
            enrichApplications(Collections.singletonList(app));
        }
        return app;
    }

    public PageResult<PickDocument> listDocuments(PickDocument pickDocument, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, size);
        int offset = (safePage - 1) * safeSize;

        long total = documentMapper.count(pickDocument);
        if (total <= 0) {
            return PageResult.of(0L, Collections.emptyList(), safePage, safeSize);
        }
        List<PickDocument> rows = documentMapper.selectPage(pickDocument, offset, safeSize);
        if (rows != null && !rows.isEmpty()) {
            enrichDocuments(rows);
        }
        return PageResult.of(total, rows == null ? Collections.emptyList() : rows, safePage, safeSize);
    }

    public PickDocument getDocumentById(Long pickId) {
        PickDocument doc = documentMapper.selectById(pickId);
        if (doc != null) {
            enrichDocuments(Collections.singletonList(doc));
        }
        return doc;
    }

    private void enrichDocuments(List<PickDocument> docs) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        Set<Long> storageIds = docs.stream().map(PickDocument::getStorageId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Storage> storageMap = basicDataCacheService != null && !storageIds.isEmpty()
                ? basicDataCacheService.getStorageMap(storageIds) : Collections.emptyMap();

        Map<Long, PickApplication> appMap = new HashMap<>();
        Set<Long> matIds = new HashSet<>();
        for (PickDocument doc : docs) {
            if (doc.getApplicationId() != null && !appMap.containsKey(doc.getApplicationId())) {
                PickApplication app = applicationMapper.selectById(doc.getApplicationId());
                if (app != null) {
                    appMap.put(doc.getApplicationId(), app);
                    if (app.getMaterialId() != null) {
                        matIds.add(app.getMaterialId());
                    }
                }
            }
        }
        Map<Long, Material> matMap = basicDataCacheService != null && !matIds.isEmpty()
                ? basicDataCacheService.getMaterialMap(matIds) : Collections.emptyMap();

        for (PickDocument doc : docs) {
            Storage st = storageMap.get(doc.getStorageId());
            if (st != null) {
                doc.setStorageName(st.getStorageName());
            }
            PickApplication app = appMap.get(doc.getApplicationId());
            if (app != null) {
                doc.setApplicationNo(app.getApplicationNo());
                doc.setProdWorkOrderNo(app.getProdWorkOrderNo());
                doc.setMaterialId(app.getMaterialId());
                Material mat = app.getMaterialId() != null ? matMap.get(app.getMaterialId()) : null;
                if (mat != null) {
                    doc.setMaterialCode(mat.getMaterialCode());
                    doc.setMaterialName(mat.getMaterialName());
                } else {
                    doc.setMaterialName(app.getWorkOrderNo());
                }
            }
        }
    }

    private void enrichApplications(List<PickApplication> list) {
        if (list == null || list.isEmpty()) {
            return;
        }

        Set<Long> materialIds = list.stream().map(PickApplication::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> materialMap = new HashMap<>();
        if (!materialIds.isEmpty()) {
            if (basicDataCacheService != null) {
                materialMap.putAll(basicDataCacheService.getMaterialMap(materialIds));
            } else if (materialMapper != null) {
                List<Material> mats = materialMapper.selectByIds(materialIds);
                if (mats != null) {
                    for (Material m : mats) {
                        if (m != null && m.getMaterialId() != null) {
                            materialMap.put(m.getMaterialId(), m);
                        }
                    }
                }
            }
        }

        Set<Long> userIds = new HashSet<>();
        for (PickApplication app : list) {
            if (app.getApplicantId() != null) userIds.add(app.getApplicantId());
            if (app.getApproverId() != null) userIds.add(app.getApproverId());
            if (app.getApprovedBy() != null) userIds.add(app.getApprovedBy());
        }
        Map<Long, String> userNameMap = new HashMap<>();
        if (!userIds.isEmpty() && userMapper != null) {
            List<User> users = userMapper.selectByIds(userIds);
            if (users != null) {
                for (User u : users) {
                    if (u != null && u.getUserId() != null) {
                        userNameMap.put(u.getUserId(), u.getRealName() != null ? u.getRealName() : u.getUsername());
                    }
                }
            }
        }

        for (PickApplication app : list) {
            Material mat = app.getMaterialId() == null ? null : materialMap.get(app.getMaterialId());
            if (mat != null) {
                app.setMaterialCode(mat.getMaterialCode());
                app.setMaterialName(mat.getMaterialName());
                if (app.getApproverId() == null && mat.getManagerId() != null) {
                    app.setApproverId(mat.getManagerId());
                }
            } else {
                app.setMaterialName(app.getWorkOrderNo());
            }

            if (app.getApplicantId() != null) {
                app.setApplicantName(userNameMap.get(app.getApplicantId()));
            }
            if (app.getApproverId() != null) {
                app.setApproverName(userNameMap.get(app.getApproverId()));
            }
            if (app.getApprovedBy() != null) {
                app.setApprovedByName(userNameMap.get(app.getApprovedBy()));
            }
        }
    }
}
