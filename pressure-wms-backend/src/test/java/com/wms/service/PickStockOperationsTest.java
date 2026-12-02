package com.wms.service;

import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.mapper.PickDetailMapper;
import com.wms.service.pick.PickStockOperations;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PickStockOperationsTest {
    private final PickDetailMapper mapper = mock(PickDetailMapper.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private final PickStockOperations operations = new PickStockOperations(mapper, inventory);

    private PickDetail detail(long material) {
        var row = new PickDetail();
        row.setMaterialId(material);
        row.setLocationId(1L);
        row.setBatchNo("B1");
        row.setPlannedQuantity(BigDecimal.ONE);
        return row;
    }

    @Test
    void oppositeRequestsReserveInSameOrderAndKeepDisplayOrder() {
        var a = detail(1);
        var b = detail(2);
        var document = new PickDocument();
        document.setPickId(8L);
        operations.reserveDetails(document, List.of(b, a), 9L);
        operations.reserveDetails(document, List.of(a, b), 9L);
        var order = inOrder(inventory, mapper);
        for (var requested : List.of(List.of(b, a), List.of(a, b))) {
            for (long material : List.of(1L, 2L)) {
                order.verify(inventory).lockStock(material, 1L, "B1", BigDecimal.ONE, 9L, "PICK", 8L);
            }
            for (var row : requested) order.verify(mapper).insert(row);
        }
    }

    @Test
    void threePartialReturnsEachWriteAnEntryAndPreserveOriginalRemark() {
        var row = detail(1);
        row.setPickId(8L);
        row.setDetailId(7L);
        row.setCheckStatus("PASS");
        row.setActualQuantity(BigDecimal.valueOf(3));
        row.setCheckRemark("x".repeat(200));
        when(mapper.selectById(7L)).thenReturn(row);
        var document = new PickDocument();
        document.setPickId(8L);
        var item = new PickReturnRequest.PickReturnItem();
        item.setDetailId(7L);
        item.setReturnQuantity(BigDecimal.ONE);
        for (int i = 1; i <= 3; i++) {
            var reason = "r".repeat(201) + i;
            operations.returnItems(document, List.of(item), 9L, reason);
            verify(mapper).insertReturn(7L, BigDecimal.ONE, 9L, reason);
            assertEquals(BigDecimal.valueOf(i), row.getReturnedQuantity());
        }
        assertEquals("x".repeat(200), row.getCheckRemark());
        verify(inventory, times(3)).inbound(1L, 1L, "B1", BigDecimal.ONE, "PICK_RETURN", 8L, 9L);
    }
}
