package com.wms.service;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.InventoryQueryRequest;
import com.wms.dto.InventoryResponse;
import com.wms.dto.InventoryWarning;
import com.wms.entity.Inventory;
import com.wms.entity.InventoryWarningConfig;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.mapper.InventoryMapper;
import com.wms.mapper.InventoryTransactionMapper;
import com.wms.mapper.InventoryWarningConfigMapper;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.OutboundDetailMapper;
import com.wms.mapper.OutboundDocumentMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.StorageMapper;
import com.wms.service.impl.InventoryServiceImpl;
import com.wms.service.impl.OutboundServiceImpl;
import com.wms.service.impl.PickServiceImpl;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WmsTransactionLoopTest {

    @Test
    void outboundUsesAtomicCasAndRejectsConcurrentOversell() {
        InventoryMapper inventoryMapper = mock(InventoryMapper.class);
        InventoryTransactionMapper txMapper = mock(InventoryTransactionMapper.class);
        InventoryWarningConfigMapper warnMapper = mock(InventoryWarningConfigMapper.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        LocationMapper locationMapper = mock(LocationMapper.class);
        StorageMapper storageMapper = mock(StorageMapper.class);

        Material mat = new Material();
        mat.setMaterialId(10L);
        Location loc = new Location();
        loc.setLocationId(20L);
        when(materialMapper.selectByIds(anyCollection())).thenReturn(Collections.singletonList(mat));
        when(locationMapper.selectByIds(anyCollection())).thenReturn(Collections.singletonList(loc));

        Inventory snapshot = new Inventory();
        snapshot.setInventoryId(100L);
        snapshot.setMaterialId(10L);
        snapshot.setLocationId(20L);
        snapshot.setBatchNo("B01");
        snapshot.setQuantity(new BigDecimal("10"));
        snapshot.setLockedQuantity(BigDecimal.ZERO);
        when(inventoryMapper.selectByUniqueKey(10L, 20L, "B01")).thenReturn(snapshot);

        // 模拟高并发下另一线程已抢先扣完库存，CAS 条件更新返回 0 行
        when(inventoryMapper.deductAvailableQuantity(100L, new BigDecimal("8"))).thenReturn(0);
        Inventory depleted = new Inventory();
        depleted.setQuantity(new BigDecimal("2"));
        depleted.setLockedQuantity(BigDecimal.ZERO);
        when(inventoryMapper.selectById(100L)).thenReturn(depleted);

        BasicDataCacheService cache = new BasicDataCacheService(materialMapper, locationMapper, storageMapper);
        InventoryServiceImpl service = new InventoryServiceImpl(inventoryMapper, txMapper, warnMapper, cache);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.outbound(10L, 20L, "B01", new BigDecimal("8"), "OUTBOUND", 1L, 1L));
        assertTrue(ex.getMessage().contains("库存不足"));
        verify(txMapper, never()).insert(any());
    }

    @Test
    void outboundConfirmDeductsInventoryAndPreventsDuplicateConfirm() {
        OutboundDocumentMapper docMapper = mock(OutboundDocumentMapper.class);
        OutboundDetailMapper detailMapper = mock(OutboundDetailMapper.class);
        PickDocumentMapper pickMapper = mock(PickDocumentMapper.class);
        InventoryService inventoryService = mock(InventoryService.class);
        BasicDataCacheService cache = mock(BasicDataCacheService.class);

        OutboundDocument doc = new OutboundDocument();
        doc.setOutboundId(55L);
        doc.setStatus("DRAFT");
        doc.setOperatorId(9L);
        when(docMapper.selectById(55L)).thenReturn(doc);
        when(docMapper.selectByIdForUpdate(55L)).thenReturn(doc);

        OutboundDetail d1 = new OutboundDetail();
        d1.setMaterialId(101L);
        d1.setLocationId(201L);
        d1.setBatchNo("BATCH-1");
        d1.setQuantity(new BigDecimal("5"));
        when(detailMapper.selectByOutboundId(55L)).thenReturn(Collections.singletonList(d1));

        when(docMapper.updateStatusCas(55L, "DRAFT", "COMPLETED")).thenReturn(1).thenReturn(0);

        OutboundServiceImpl service = new OutboundServiceImpl(docMapper, detailMapper, pickMapper, inventoryService, cache);
        assertTrue(service.confirm(55L));
        verify(inventoryService, times(1))
                .outbound(101L, 201L, "BATCH-1", new BigDecimal("5"), "OUTBOUND", 55L, 9L);

        // 并发第二次确认：CAS 返回 0，拒绝重复扣库存
        assertThrows(BusinessException.class, () -> service.confirm(55L));
        verify(inventoryService, times(1)).outbound(anyLong(), anyLong(), anyString(), any(), anyString(), anyLong(), anyLong());
    }

    @Test
    void pickLifecycleLocksConsumesUnlocksAndUsesDatabasePagination() {
        PickApplicationMapper appMapper = mock(PickApplicationMapper.class);
        PickDetailMapper detailMapper = mock(PickDetailMapper.class);
        PickDocumentMapper docMapper = mock(PickDocumentMapper.class);
        InventoryService inventoryService = mock(InventoryService.class);

        PickServiceImpl service = new PickServiceImpl(appMapper, detailMapper, docMapper, inventoryService);

        // 1. 验证物理分页（不再调用全表 selectList + subList）
        PickApplication filter = new PickApplication();
        filter.setStatus("APPROVED");
        when(appMapper.count(filter)).thenReturn(25L);
        when(appMapper.selectPage(filter, 10, 10)).thenReturn(Collections.singletonList(filter));
        PageResult<PickApplication> page = service.listApplications(filter, 2, 10);
        assertEquals(25L, page.getTotal());
        assertEquals(1, page.getRows().size());
        verify(appMapper, times(1)).selectPage(filter, 10, 10);
        verify(appMapper, never()).selectList(any());

        // 2. 验证执行领料 -> 锁库
        PickDocument createdDoc = new PickDocument();
        createdDoc.setPickId(88L);
        createdDoc.setApplicationId(7L);
        createdDoc.setOperatorId(3L);
        createdDoc.setStatus("CREATED");
        when(docMapper.selectById(88L)).thenReturn(createdDoc);
        when(docMapper.selectByIdForUpdate(88L)).thenReturn(createdDoc);
        when(docMapper.updateStatusCas(88L, "CREATED", "PICKING")).thenReturn(1);

        PickDetail passItem = new PickDetail();
        passItem.setDetailId(1L);
        passItem.setMaterialId(11L);
        passItem.setLocationId(22L);
        passItem.setBatchNo("B-PASS");
        passItem.setPlannedQuantity(new BigDecimal("10"));

        PickDetail failItem = new PickDetail();
        failItem.setDetailId(2L);
        failItem.setMaterialId(12L);
        failItem.setLocationId(23L);
        failItem.setBatchNo("B-FAIL");
        failItem.setPlannedQuantity(new BigDecimal("4"));

        service.executePick(88L, Arrays.asList(passItem, failItem), 3L);
        verify(inventoryService).lockStock(11L, 22L, "B-PASS", new BigDecimal("10"), 3L, "PICK", 88L);
        verify(inventoryService).lockStock(12L, 23L, "B-FAIL", new BigDecimal("4"), 3L, "PICK", 88L);

        // 3. 验证完结领料 -> PASS 走 consumeLockedStock，FAIL 走 unlockStock 释放锁定
        createdDoc.setStatus("CHECKING");
        when(docMapper.updateStatusCas(88L, "CHECKING", "COMPLETED")).thenReturn(1);
        passItem.setCheckStatus("PASS");
        passItem.setActualQuantity(new BigDecimal("8"));
        failItem.setCheckStatus("FAIL");
        failItem.setActualQuantity(BigDecimal.ZERO);
        when(detailMapper.selectByPickId(88L)).thenReturn(Arrays.asList(passItem, failItem));

        service.completePick(88L, "张三");
        verify(inventoryService).consumeLockedStock(11L, 22L, "B-PASS",
                new BigDecimal("10"), new BigDecimal("8"), 3L, "PICK", 88L);
        verify(inventoryService).unlockStock(12L, 23L, "B-FAIL",
                new BigDecimal("4"), 3L, "PICK", 88L);
    }

    @Test
    void inventoryListAndWarningsBatchQueriesWithoutNPlusOne() {
        InventoryMapper inventoryMapper = mock(InventoryMapper.class);
        InventoryTransactionMapper txMapper = mock(InventoryTransactionMapper.class);
        InventoryWarningConfigMapper warnMapper = mock(InventoryWarningConfigMapper.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        LocationMapper locationMapper = mock(LocationMapper.class);
        StorageMapper storageMapper = mock(StorageMapper.class);

        Inventory inv1 = new Inventory();
        inv1.setMaterialId(1L);
        inv1.setLocationId(10L);
        inv1.setQuantity(new BigDecimal("20"));
        inv1.setLockedQuantity(new BigDecimal("5"));

        Inventory inv2 = new Inventory();
        inv2.setMaterialId(2L);
        inv2.setLocationId(11L);
        inv2.setQuantity(new BigDecimal("30"));
        inv2.setLockedQuantity(BigDecimal.ZERO);

        Inventory inv3 = new Inventory();
        inv3.setMaterialId(1L);
        inv3.setLocationId(11L);
        inv3.setQuantity(new BigDecimal("15"));
        inv3.setLockedQuantity(BigDecimal.ZERO);

        InventoryQueryRequest query = new InventoryQueryRequest();
        when(inventoryMapper.selectPage(0, 10, query)).thenReturn(Arrays.asList(inv1, inv2, inv3));
        when(inventoryMapper.count(query)).thenReturn(3L);

        Material m1 = new Material(); m1.setMaterialId(1L); m1.setMaterialCode("M1"); m1.setMaterialName("压力表A");
        Material m2 = new Material(); m2.setMaterialId(2L); m2.setMaterialCode("M2"); m2.setMaterialName("压力表B");
        Location l1 = new Location(); l1.setLocationId(10L); l1.setLocationCode("A-01");
        Location l2 = new Location(); l2.setLocationId(11L); l2.setLocationCode("A-02");
        when(materialMapper.selectByIds(anyCollection())).thenReturn(Arrays.asList(m1, m2));
        when(locationMapper.selectByIds(anyCollection())).thenReturn(Arrays.asList(l1, l2));

        BasicDataCacheService cache = new BasicDataCacheService(materialMapper, locationMapper, storageMapper);
        InventoryServiceImpl service = new InventoryServiceImpl(inventoryMapper, txMapper, warnMapper, cache);

        PageResult<InventoryResponse> res = service.list(query, 1, 10);
        assertEquals(3, res.getRows().size());
        assertEquals(new BigDecimal("15"), res.getRows().get(0).getAvailableQuantity());
        assertEquals("压力表A", res.getRows().get(0).getMaterialName());

        // 3 条库存记录只触发 1 次批量查物料、1 次批量查库位，0 次单条 selectById
        verify(materialMapper, times(1)).selectByIds(anyCollection());
        verify(locationMapper, times(1)).selectByIds(anyCollection());
        verify(materialMapper, never()).selectById(anyLong());
        verify(locationMapper, never()).selectById(anyLong());

        // 预警汇总查询同样只触发 1 次聚合 SQL
        InventoryWarningConfig cfg1 = new InventoryWarningConfig();
        cfg1.setMaterialId(1L); cfg1.setWarnType("LOW"); cfg1.setMinThreshold(new BigDecimal("50"));
        InventoryWarningConfig cfg2 = new InventoryWarningConfig();
        cfg2.setMaterialId(2L); cfg2.setWarnType("LOW"); cfg2.setMinThreshold(new BigDecimal("10"));
        when(warnMapper.selectEnabled()).thenReturn(Arrays.asList(cfg1, cfg2));

        Map<String, Object> sumRow1 = new HashMap<>();
        sumRow1.put("materialId", 1L);
        sumRow1.put("totalQuantity", new BigDecimal("35"));
        Map<String, Object> sumRow2 = new HashMap<>();
        sumRow2.put("materialId", 2L);
        sumRow2.put("totalQuantity", new BigDecimal("30"));
        when(inventoryMapper.sumQuantityByMaterialIds(anyCollection())).thenReturn(Arrays.asList(sumRow1, sumRow2));

        List<InventoryWarning> warnings = service.getInventoryWarnings();
        assertEquals(1, warnings.size());
        assertEquals("LOW", warnings.get(0).getWarningLevel());
        verify(inventoryMapper, times(1)).sumQuantityByMaterialIds(anyCollection());
        verify(inventoryMapper, never()).sumQuantityByMaterialId(anyLong());
    }
}
