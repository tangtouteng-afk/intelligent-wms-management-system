package com.wms.service;

import com.wms.common.exception.BusinessException;
import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.service.impl.PickServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PickReturnRequestTest {
    private final PickDocumentMapper documents = mock(PickDocumentMapper.class);
    private final PickDetailMapper details = mock(PickDetailMapper.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private final PickServiceImpl service = new PickServiceImpl(mock(PickApplicationMapper.class),
            details, documents, inventory);

    private PickReturnRequest request(String key) {
        PickDocument doc = new PickDocument();
        doc.setPickId(1L);
        doc.setOperatorId(99L);
        doc.setStatus("COMPLETED");
        when(documents.selectByIdForUpdate(1L)).thenReturn(doc);
        PickDetail row = new PickDetail();
        row.setDetailId(2L);
        row.setPickId(1L);
        row.setMaterialId(3L);
        row.setLocationId(4L);
        row.setBatchNo("B");
        row.setCheckStatus("PASS");
        row.setActualQuantity(BigDecimal.TEN);
        when(details.selectById(2L)).thenReturn(row);
        var item = new PickReturnRequest.PickReturnItem();
        item.setDetailId(2L);
        item.setReturnQuantity(BigDecimal.ONE);
        var request = new PickReturnRequest();
        request.setRequestId(key);
        request.setReason("surplus");
        request.setItems(List.of(item));
        return request;
    }

    @Test
    void replayIsSuccessfulAndEditedReplayCannotWriteAgain() {
        var request = request("return-1");
        service.returnPick(1L, request, 7L);
        var fingerprint = ArgumentCaptor.forClass(String.class);
        verify(documents).recordReturnRequest(eq(1L), eq(7L), eq("return-1"), fingerprint.capture());
        when(documents.findReturnFingerprint(1L, 7L, "return-1")).thenReturn(fingerprint.getValue());
        request.getItems().get(0).setReturnQuantity(new BigDecimal("1.00"));
        service.returnPick(1L, request, 7L);
        request.setReason("changed");
        assertThrows(BusinessException.class, () -> service.returnPick(1L, request, 7L));
        verify(details).insertReturn(2L, BigDecimal.ONE, 7L, "surplus");
        verify(inventory).inbound(3L, 4L, "B", BigDecimal.ONE, "PICK_RETURN", 1L, 7L);
        verifyNoMoreInteractions(inventory);
    }

    @Test
    void legacyRequestWorksWithLoggedInOperatorAndMissingIdentityCannotWrite() {
        var request = request(null);
        assertThrows(BusinessException.class, () -> service.returnPick(1L, request, null));
        verifyNoInteractions(inventory);
        service.returnPick(1L, request, 7L);
        verify(details).insertReturn(2L, BigDecimal.ONE, 7L, "surplus");
        verify(documents, never()).recordReturnRequest(anyLong(), anyLong(), anyString(), anyString());
    }
}
