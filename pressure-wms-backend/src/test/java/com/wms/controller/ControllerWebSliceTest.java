package com.wms.controller;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.GlobalExceptionHandler;
import com.wms.dto.MaterialResponse;
import com.wms.dto.WarehouseResponse;
import com.wms.service.MaterialService;
import com.wms.service.OutboundService;
import com.wms.service.WarehouseService;
import com.wms.service.CompanyService;
import org.apache.shiro.authz.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 业务 Controller Web 层 MockMvc 切片测试（验证路由映射、参数校验、业务异常与 Shiro 403 统一处理）。
 */
@ExtendWith(MockitoExtension.class)
class ControllerWebSliceTest {

    @Mock
    private MaterialService materialService;

    @Mock
    private WarehouseService warehouseService;

    @Mock
    private CompanyService companyService;

    @Mock
    private OutboundService outboundService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MaterialController materialController = new MaterialController(materialService);
        WarehouseController warehouseController = new WarehouseController(warehouseService, companyService);
        OutboundController outboundController = new OutboundController(outboundService);

        mockMvc = MockMvcBuilders
                .standaloneSetup(materialController, warehouseController, outboundController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/material/list 返回物料列表")
    void materialListReturnsOk() throws Exception {
        MaterialResponse item = new MaterialResponse();
        item.setMaterialId(1L);
        item.setMaterialName("不锈钢压力表表壳");
        when(materialService.listAll()).thenReturn(List.of(item));

        mockMvc.perform(get("/api/material/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].materialName").value("不锈钢压力表表壳"));
    }

    @Test
    @DisplayName("POST /api/material/create 唯一键冲突返回 409")
    void materialCreateDuplicateKeyReturns409() throws Exception {
        when(materialService.create(any()))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'MAT-001' for key 'uk_material_code'"));

        mockMvc.perform(post("/api/material/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialCode\":\"MAT-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    @DisplayName("GET /api/warehouse/list 返回仓库列表")
    void warehouseListReturnsOk() throws Exception {
        WarehouseResponse wh = new WarehouseResponse();
        wh.setWarehouseId(2L);
        wh.setWarehouseName("成品一号仓");
        when(warehouseService.listAllWarehouses()).thenReturn(List.of(wh));

        mockMvc.perform(get("/api/warehouse/list"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].warehouseName").value("成品一号仓"));
    }

    @Test
    void warehouseCompanyOptionsUseWarehousePermissionAndReturnOnlySelectorFields() throws Exception {
        com.wms.entity.Company company = new com.wms.entity.Company();
        company.setCompanyId(3L);
        company.setCompanyName("测试企业");
        company.setContactPhone("private");
        when(companyService.listAll()).thenReturn(List.of(company));
        mockMvc.perform(get("/api/warehouse/company-options"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].companyId").value(3))
                .andExpect(jsonPath("$.data[0].companyName").value("测试企业"))
                .andExpect(jsonPath("$.data[0].contactPhone").doesNotExist());
    }

    @Test
    void warehouseFormsRejectMissingRequiredFieldsBeforeWriting() throws Exception {
        for (String path : List.of("/api/warehouse/create", "/api/warehouse/storage/create", "/api/warehouse/location/create")) {
            mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(jsonPath("$.code").value(400));
        }
        org.mockito.Mockito.verifyNoInteractions(warehouseService);
    }

    @Test
    void inboundDetailIncludesTheMaterialCodeUsedByTheFrontend() throws Exception {
        com.wms.service.InboundService service = org.mockito.Mockito.mock(com.wms.service.InboundService.class);
        com.wms.mapper.MaterialMapper materials = org.mockito.Mockito.mock(com.wms.mapper.MaterialMapper.class);
        com.wms.entity.InboundDetail detail = new com.wms.entity.InboundDetail();
        detail.setMaterialId(7L);
        com.wms.entity.InboundDocument document = new com.wms.entity.InboundDocument();
        document.setDetails(List.of(detail));
        com.wms.entity.Material material = new com.wms.entity.Material();
        material.setMaterialCode("MAT-7");
        when(service.getInboundDetail(1L)).thenReturn(document);
        when(materials.selectById(7L)).thenReturn(material);
        MockMvc inboundMvc = MockMvcBuilders.standaloneSetup(new InboundController(service, materials)).build();
        inboundMvc.perform(get("/api/inbound/detail/1"))
                .andExpect(jsonPath("$.data.details[0].materialCode").value("MAT-7"));
    }

    @Test
    @DisplayName("DELETE /api/warehouse/{id} 外键约束冲突返回 400")
    void warehouseDeleteConstraintViolationReturns400() throws Exception {
        when(warehouseService.deleteWarehouse(2L))
                .thenThrow(new DataIntegrityViolationException("Cannot delete or update a parent row: a foreign key constraint fails"));

        mockMvc.perform(delete("/api/warehouse/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("PUT /api/outbound/{id}/confirm 业务异常映射为 400")
    void outboundConfirmBusinessExceptionReturns400() throws Exception {
        when(outboundService.confirm(10L)).thenThrow(new BusinessException("库存不足"));

        mockMvc.perform(put("/api/outbound/10/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("库存不足"));
    }

    @Test
    @DisplayName("PUT /api/outbound/{id}/confirm 成功确认出库")
    void outboundConfirmReturnsTrue() throws Exception {
        when(outboundService.confirm(10L)).thenReturn(true);

        mockMvc.perform(put("/api/outbound/10/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(true));
    }

    @Test
    @DisplayName("DELETE /api/material/{id} 无权限时由 GlobalExceptionHandler 返回 403")
    void unauthorizedExceptionReturns403() throws Exception {
        when(materialService.delete(1L)).thenThrow(new UnauthorizedException("missing basic:material:delete"));

        mockMvc.perform(delete("/api/material/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("您没有权限执行此操作"));
    }
}
