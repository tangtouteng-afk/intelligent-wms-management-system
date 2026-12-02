package com.wms.service;

import com.wms.common.exception.BusinessException;
import com.wms.entity.PickApplication;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.service.impl.PickServiceImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PickSubmissionConcurrencyTest {
    @Test
    void staleDraftCannotOverwriteAnApprovalAndSubmissionDoesNotWriteOtherFields() {
        PickApplicationMapper applications = mock(PickApplicationMapper.class);
        PickServiceImpl service = new PickServiceImpl(applications, mock(PickDetailMapper.class),
                mock(PickDocumentMapper.class), mock(InventoryService.class));
        PickApplication snapshot = new PickApplication();
        snapshot.setApplicationId(1L);
        snapshot.setStatus("DRAFT");
        snapshot.setRemark("old remark");
        when(applications.selectById(1L)).thenReturn(snapshot);
        when(applications.updateStatusCas(1L, "DRAFT", "SUBMITTED")).thenReturn(0);
        assertThrows(BusinessException.class, () -> service.submitApplication(1L));
        verify(applications, never()).updateById(any());
        when(applications.updateStatusCas(1L, "DRAFT", "SUBMITTED")).thenReturn(1);
        service.submitApplication(1L);
        verify(applications, times(2)).updateStatusCas(1L, "DRAFT", "SUBMITTED");
        verify(applications, never()).updateById(any());
    }
}
