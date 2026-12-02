package com.wms.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wms.dto.CountCreateRequest;
import com.wms.dto.InboundCreateRequest;
import com.wms.dto.PurchaseOrderCreateRequest;
import com.wms.dto.PickRequest;
import com.wms.entity.Location;
import com.wms.entity.Storage;
import com.wms.entity.Warehouse;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.StorageMapper;
import com.wms.mapper.WarehouseMapper;
import com.wms.service.impl.WarehouseServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BackendRefactorContractTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    @Test
    void receiptAndCountKeepTheActiveNestedContractAndIgnoreHistoricalFields() throws Exception {
        InboundCreateRequest receipt = json.readValue("""
                {"document":{"storageId":7},"details":[{"materialId":3,"quantity":2}],
                 "storageId":999,"detailList":[{"materialId":999}]}
                """, InboundCreateRequest.class);
        assertEquals(7L, receipt.getDocument().getStorageId());
        assertEquals(3L, receipt.getDetails().get(0).getMaterialId());
        assertFalse(json.valueToTree(receipt).has("detailList"));
        assertFalse(json.valueToTree(receipt).has("storageId"));

        CountCreateRequest count = json.readValue("""
                {"count":{"storageId":8},"details":[{"materialId":4}],
                 "storageId":999,"counterId":999,"detailList":[]}
                """, CountCreateRequest.class);
        assertEquals(8L, count.getCount().getStorageId());
        assertEquals(4L, count.getDetails().get(0).getMaterialId());
        assertFalse(json.valueToTree(count).has("counterId"));
    }

    @Test
    void purchaseUsesFlatFieldsEvenWhenHistoricalNestedFieldsArePresent() throws Exception {
        PurchaseOrderCreateRequest order = json.readValue("""
                {"supplierId":5,"detailList":[{"materialId":6,"quantity":2,"unitPrice":3}],
                 "order":{"supplierId":999},"details":[{"materialId":999}]}
                """, PurchaseOrderCreateRequest.class);
        assertEquals(5L, order.getSupplierId());
        assertEquals(6L, order.getDetailList().get(0).getMaterialId());
        JsonNode output = json.valueToTree(order);
        assertFalse(output.has("order"));
        assertFalse(output.has("details"));
        assertTrue(output.has("detailList"));
    }

    @Test
    void pickApplicationStillAcceptsLegacyIgnoredDetails() throws Exception {
        PickRequest request = json.readValue("""
                {"application":{"materialId":4,"quantity":2},"details":[{"materialId":999}]}
                """, PickRequest.class);
        assertEquals(4L, request.getApplication().getMaterialId());
        assertEquals(2, request.getApplication().getQuantity().intValueExact());
        assertFalse(json.valueToTree(request).has("details"));
    }

    @Test
    void warehouseTreeKeepsParentageSourceOrderEmptyParentsAndOccupancy() {
        WarehouseMapper warehouses = mock(WarehouseMapper.class);
        StorageMapper storages = mock(StorageMapper.class);
        LocationMapper locations = mock(LocationMapper.class);
        WarehouseServiceImpl service = new WarehouseServiceImpl(warehouses, storages, locations,
                mock(BasicDataCacheService.class));
        Warehouse first = new Warehouse(); first.setWarehouseId(2L);
        Warehouse second = new Warehouse(); second.setWarehouseId(1L);
        Warehouse empty = new Warehouse(); empty.setWarehouseId(3L);
        Storage a = new Storage(); a.setStorageId(10L); a.setWarehouseId(1L);
        Storage b = new Storage(); b.setStorageId(20L); b.setWarehouseId(2L);
        Storage c = new Storage(); c.setStorageId(30L); c.setWarehouseId(1L);
        Location occupied = new Location(); occupied.setLocationId(100L);
        occupied.setStorageId(30L); occupied.setIsOccupied(1);
        when(warehouses.selectAll()).thenReturn(List.of(first, second, empty));
        when(storages.selectAll()).thenReturn(List.of(a, b, c));
        when(locations.selectAll()).thenReturn(List.of(occupied));

        var tree = service.getStructure();
        assertEquals(List.of(2L, 1L, 3L), tree.stream().map(w -> w.getWarehouseId()).toList());
        assertEquals(20L, tree.get(0).getStorages().get(0).getStorageId());
        assertEquals(List.of(10L, 30L), tree.get(1).getStorages().stream().map(s -> s.getStorageId()).toList());
        assertTrue(tree.get(1).getStorages().get(0).getLocations().isEmpty());
        assertEquals(100L, tree.get(1).getStorages().get(1).getLocations().get(0).getLocationId());
        assertEquals(1, tree.get(1).getStorages().get(1).getLocations().get(0).getIsOccupied());
        assertTrue(tree.get(2).getStorages().isEmpty());
        verify(warehouses, times(1)).selectAll();
        verify(storages, times(1)).selectAll();
        verify(locations, times(1)).selectAll();
    }
}
