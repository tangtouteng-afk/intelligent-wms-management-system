package com.wms.controller;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.GlobalExceptionHandler;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.PurchaseOrderDetail;
import com.wms.mapper.PurchaseOrderMapper;
import com.wms.service.PurchaseOrderService;
import com.wms.service.impl.PurchaseOrderServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class PurchaseValidationTest {
    private final PurchaseOrderService service = mock(PurchaseOrderService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PurchaseOrderController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void createAndUpdateRejectMissingNestedOrInvalidAmountsBeforeCallingTheService() throws Exception {
        for (String detail : List.of("null", "[]", "[null]", "[{}]",
                "[{\"materialId\":1,\"quantity\":0,\"unitPrice\":1}]",
                "[{\"materialId\":1,\"quantity\":1,\"unitPrice\":-1}]",
                "[{\"materialId\":1,\"quantity\":1}]")) {
            String body = "{\"poId\":1,\"supplierId\":1,\"detailList\":" + detail + "}";
            mvc.perform(post("/api/purchase-order/create").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(jsonPath("$.code").value(400));
            mvc.perform(put("/api/purchase-order/update").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(jsonPath("$.code").value(400));
        }
        for (String body : List.of("{}", "{\"poId\":1}",
                "{\"poId\":1,\"detailList\":[{\"materialId\":1,\"quantity\":1,\"unitPrice\":0}]}")) {
            mvc.perform(put("/api/purchase-order/update").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(jsonPath("$.code").value(400));
        }
        verifyNoInteractions(service);
    }

    @Test
    void zeroPriceIsValidAndOnlyUpdateRequiresAnOrderId() throws Exception {
        String detail = "\"supplierId\":1,\"detailList\":[{\"materialId\":1,\"quantity\":1,\"unitPrice\":0}]";
        when(service.createOrder(any(), any())).thenReturn(1L);
        mvc.perform(post("/api/purchase-order/create").contentType(MediaType.APPLICATION_JSON).content("{" + detail + "}"))
                .andExpect(jsonPath("$.code").value(200));
        mvc.perform(put("/api/purchase-order/update").contentType(MediaType.APPLICATION_JSON).content("{" + detail + "}"))
                .andExpect(jsonPath("$.code").value(400));
        mvc.perform(put("/api/purchase-order/update").contentType(MediaType.APPLICATION_JSON).content("{\"poId\":1," + detail + "}"))
                .andExpect(jsonPath("$.code").value(200));
        verify(service, times(1)).updateOrder(any(), any());
    }

    @Test
    void directServiceUpdatesAlsoRejectInvalidDetailsBeforeAnyDatabaseMutation() {
        PurchaseOrderMapper orders = mock(PurchaseOrderMapper.class);
        PurchaseOrderServiceImpl implementation = new PurchaseOrderServiceImpl(orders, null, null, null, null, null);
        PurchaseOrder order = new PurchaseOrder(); order.setPoId(1L); order.setSupplierId(1L);
        PurchaseOrderDetail detail = new PurchaseOrderDetail(); detail.setMaterialId(1L);
        detail.setQuantity(BigDecimal.ONE); detail.setUnitPrice(new BigDecimal("-1"));
        assertThrows(BusinessException.class, () -> implementation.updateOrder(order, List.of(detail)));
        assertThrows(BusinessException.class, () -> implementation.updateOrder(order, Arrays.asList((PurchaseOrderDetail) null)));
        assertThrows(BusinessException.class, () -> implementation.updateOrder(order, null));
        verifyNoInteractions(orders);
    }
}
