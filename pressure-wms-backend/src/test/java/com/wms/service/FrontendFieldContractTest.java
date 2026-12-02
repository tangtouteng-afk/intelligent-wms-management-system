package com.wms.service;

import com.wms.common.exception.BusinessException;
import com.wms.dto.InventoryWarningConfigRequest;
import com.wms.dto.LocationRequest;
import com.wms.entity.InventoryWarningConfig;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.mapper.InventoryMapper;
import com.wms.mapper.InventoryTransactionMapper;
import com.wms.mapper.InventoryWarningConfigMapper;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.StorageMapper;
import com.wms.mapper.WarehouseMapper;
import com.wms.service.impl.InventoryServiceImpl;
import com.wms.service.impl.WarehouseServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FrontendFieldContractTest {
    @Test
    void invalidWarningThresholdsNeverReachPersistenceAndZeroIsValid() {
        BasicDataCacheService cache = mock(BasicDataCacheService.class);
        InventoryWarningConfigMapper mapper = mock(InventoryWarningConfigMapper.class);
        InventoryServiceImpl service = new InventoryServiceImpl(mock(InventoryMapper.class),
                mock(InventoryTransactionMapper.class), mapper, cache);
        when(cache.getMaterial(1L)).thenReturn(new Material());
        InventoryWarningConfigRequest request = new InventoryWarningConfigRequest();
        request.setMaterialId(1L);
        request.setWarnType("BOTH");
        request.setMinThreshold(BigDecimal.TEN);
        request.setMaxThreshold(BigDecimal.ONE);
        assertThrows(BusinessException.class, () -> service.saveWarningConfig(request));
        verifyNoInteractions(mapper);
        request.setMinThreshold(BigDecimal.ZERO);
        service.saveWarningConfig(request);
        ArgumentCaptor<InventoryWarningConfig> config = ArgumentCaptor.forClass(InventoryWarningConfig.class);
        verify(mapper).insert(config.capture());
        assertEquals(BigDecimal.ZERO, config.getValue().getMinThreshold());
        assertEquals(BigDecimal.ONE, config.getValue().getMaxThreshold());
    }

    @Test
    void editingLocationKeepsOccupancyMaintainedByInventory() {
        LocationMapper mapper = mock(LocationMapper.class);
        BasicDataCacheService cache = mock(BasicDataCacheService.class);
        WarehouseServiceImpl service = new WarehouseServiceImpl(mock(WarehouseMapper.class),
                mock(StorageMapper.class), mapper, cache);
        Location location = new Location();
        location.setLocationId(1L);
        location.setIsOccupied(1);
        when(mapper.selectById(1L)).thenReturn(location);
        when(mapper.update(any())).thenReturn(1);
        LocationRequest request = new LocationRequest();
        request.setLocationId(1L);
        request.setIsOccupied(0);
        assertTrue(service.updateLocation(request));
        ArgumentCaptor<Location> saved = ArgumentCaptor.forClass(Location.class);
        verify(mapper).update(saved.capture());
        assertEquals(1, saved.getValue().getIsOccupied());
        verify(cache).evictLocation(1L);
    }
}
