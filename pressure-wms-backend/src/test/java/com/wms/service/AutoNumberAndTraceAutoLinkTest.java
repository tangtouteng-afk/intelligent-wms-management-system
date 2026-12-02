package com.wms.service;

import com.wms.dto.OutboundItemRequest;
import com.wms.dto.OutboundRequest;
import com.wms.dto.TraceRequest;
import com.wms.dto.TraceResponse;
import com.wms.entity.BatchRelationship;
import com.wms.entity.FinishProduct;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.entity.ProductQcRecord;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.Storage;
import com.wms.entity.Supplier;
import com.wms.entity.TraceabilityChain;
import com.wms.mapper.BatchRelationshipMapper;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.InboundDocumentMapper;
import com.wms.mapper.OutboundDetailMapper;
import com.wms.mapper.OutboundDocumentMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.ProductQcRecordMapper;
import com.wms.mapper.PurchaseOrderMapper;
import com.wms.mapper.QcRecordMapper;
import com.wms.mapper.SupplierMapper;
import com.wms.mapper.TraceabilityChainMapper;
import com.wms.service.impl.InboundServiceImpl;
import com.wms.service.impl.OutboundServiceImpl;
import com.wms.service.impl.TraceServiceImpl;
import com.wms.util.IdGenerator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 自动编号生成、单据留空自动补号与质量追溯6节点自动贯通单元测试
 */
class AutoNumberAndTraceAutoLinkTest {

    @Test
    void idGeneratorShouldProduceUniqueBoundedCodesAcrossAllTypes() {
        String[] types = {
                "INBOUND", "OUTBOUND", "PICK", "PICK_APP", "WORK_ORDER",
                "PO", "ERP_PO", "COUNT", "QC", "PQC", "TRACE",
                "RAW_BATCH", "PRODUCT_BATCH", "SERIAL_NO", "SALES_ORDER",
                "MATERIAL", "SUPPLIER"
        };
        for (String type : types) {
            Set<String> generated = new HashSet<>();
            for (int i = 0; i < 50; i++) {
                String code = IdGenerator.generateByType(type);
                assertNotNull(code);
                assertFalse(code.trim().isEmpty());
                if ("SUPPLIER".equals(type)) {
                    assertTrue(code.length() <= 20, "Supplier code must fit VARCHAR(20): " + code);
                } else {
                    assertTrue(code.length() <= 30, "Code must fit VARCHAR(30): " + code);
                }
                assertTrue(generated.add(code), "Duplicate generated code for " + type + ": " + code);
            }
        }
    }

    @Test
    void inboundCreateShouldAutoGenerateRawBatchNoWhenBlank() {
        InboundDocumentMapper docMapper = mock(InboundDocumentMapper.class);
        InboundDetailMapper detailMapper = mock(InboundDetailMapper.class);
        QcRecordMapper qcMapper = mock(QcRecordMapper.class);
        InventoryService invService = mock(InventoryService.class);

        doAnswer(inv -> {
            InboundDocument doc = inv.getArgument(0);
            doc.setInboundId(100L);
            return 1;
        }).when(docMapper).insert(any(InboundDocument.class));

        com.wms.mapper.LocationMapper locations = mock(com.wms.mapper.LocationMapper.class);
        when(locations.activeIdsInStorage(1L)).thenReturn(Set.of(20L));
        InboundServiceImpl service = new InboundServiceImpl(docMapper, detailMapper, qcMapper, invService, locations);

        InboundDocument doc = new InboundDocument();
        doc.setInboundType("PURCHASE");
        doc.setStorageId(1L);
        doc.setOperatorId(1L);

        InboundDetail detail = new InboundDetail();
        detail.setMaterialId(10L);
        detail.setLocationId(20L);
        detail.setBatchNo(""); // 留空不填
        detail.setQuantity(new BigDecimal("50"));
        detail.setUnitPrice(new BigDecimal("12.50"));

        service.createInbound(doc, Collections.singletonList(detail));

        ArgumentCaptor<InboundDetail> captor = ArgumentCaptor.forClass(InboundDetail.class);
        verify(detailMapper).insert(captor.capture());
        String generatedBatch = captor.getValue().getBatchNo();
        assertNotNull(generatedBatch);
        assertTrue(generatedBatch.startsWith("BATCH-"), "Should auto-generate BATCH- raw batch number");
    }

    @Test
    void traceServiceShouldPersistAllFieldsAndDynamicallyDeriveAllSixNodes() {
        TraceabilityChainMapper chainMapper = mock(TraceabilityChainMapper.class);
        BatchRelationshipMapper relMapper = mock(BatchRelationshipMapper.class);
        FinishProductMapper fpMapper = mock(FinishProductMapper.class);
        SupplierMapper supplierMapper = mock(SupplierMapper.class);
        BasicDataCacheService cacheService = mock(BasicDataCacheService.class);

        InboundDetailMapper inboundDetailMapper = mock(InboundDetailMapper.class);
        InboundDocumentMapper inboundDocMapper = mock(InboundDocumentMapper.class);
        PurchaseOrderMapper poMapper = mock(PurchaseOrderMapper.class);
        PickDetailMapper pickDetailMapper = mock(PickDetailMapper.class);
        PickDocumentMapper pickDocMapper = mock(PickDocumentMapper.class);
        PickApplicationMapper pickAppMapper = mock(PickApplicationMapper.class);
        ProductQcRecordMapper pqcMapper = mock(ProductQcRecordMapper.class);
        OutboundDetailMapper outDetailMapper = mock(OutboundDetailMapper.class);
        OutboundDocumentMapper outDocMapper = mock(OutboundDocumentMapper.class);

        TraceServiceImpl traceService = new TraceServiceImpl(
                chainMapper, relMapper, fpMapper, supplierMapper, cacheService,
                new com.wms.service.trace.TraceChainEnricher(relMapper, cacheService, inboundDetailMapper,
                        inboundDocMapper, poMapper, pickDetailMapper, pickDocMapper, pickAppMapper,
                        pqcMapper, outDetailMapper, outDocMapper));
        ReflectionTestUtils.setField(traceService, "inboundDetailMapper", inboundDetailMapper);
        ReflectionTestUtils.setField(traceService, "pickDetailMapper", pickDetailMapper);
        ReflectionTestUtils.setField(traceService, "pickDocumentMapper", pickDocMapper);
        ReflectionTestUtils.setField(traceService, "pickApplicationMapper", pickAppMapper);

        // 构造6节点完整上下文数据（模拟从未手工录入追溯单的成品）
        FinishProduct fp = new FinishProduct();
        fp.setProductId(88L);
        fp.setMaterialId(501L);
        fp.setSerialNo("SN-20261128-10001");
        fp.setProductionBatchNo("PB-20261128-10001");
        fp.setStatus("OUTBOUND");
        when(fpMapper.selectById(88L)).thenReturn(fp);

        Material prodMat = new Material();
        prodMat.setMaterialId(501L);
        prodMat.setMaterialName("Y-100耐震压力表");
        when(cacheService.getMaterial(501L)).thenReturn(prodMat);

        BatchRelationship rel = new BatchRelationship();
        rel.setParentBatchNo("PB-20261128-10001");
        rel.setChildBatchNo("BATCH-20261128-20001");
        rel.setMaterialId(301L);
        rel.setRelationType("PRODUCTION");
        rel.setQuantity(new BigDecimal("2.0"));
        when(relMapper.selectByParentBatchNo("PB-20261128-10001")).thenReturn(Collections.singletonList(rel));

        InboundDetail inDetail = new InboundDetail();
        inDetail.setInboundId(701L);
        inDetail.setMaterialId(301L);
        inDetail.setBatchNo("BATCH-20261128-20001");
        when(inboundDetailMapper.selectByBatchNo("BATCH-20261128-20001")).thenReturn(Collections.singletonList(inDetail));

        InboundDocument inDoc = new InboundDocument();
        inDoc.setInboundId(701L);
        inDoc.setInboundNo("INB2026112800001");
        inDoc.setPoId(601L);
        when(inboundDocMapper.selectById(701L)).thenReturn(inDoc);

        PurchaseOrder po = new PurchaseOrder();
        po.setPoId(601L);
        po.setSupplierId(901L);
        when(poMapper.selectById(601L)).thenReturn(po);

        Supplier supplier = new Supplier();
        supplier.setSupplierId(901L);
        supplier.setSupplierName("上海精工钢材有限公司");
        when(supplierMapper.selectById(901L)).thenReturn(supplier);

        PickDetail pickDetail = new PickDetail();
        pickDetail.setPickId(801L);
        pickDetail.setBatchNo("BATCH-20261128-20001");
        when(pickDetailMapper.selectByBatchNo("BATCH-20261128-20001")).thenReturn(Collections.singletonList(pickDetail));

        PickDocument pickDoc = new PickDocument();
        pickDoc.setPickId(801L);
        pickDoc.setPickNo("LL2026112800001");
        pickDoc.setApplicationId(811L);
        when(pickDocMapper.selectById(801L)).thenReturn(pickDoc);

        PickApplication pickApp = new PickApplication();
        pickApp.setApplicationId(811L);
        pickApp.setProdWorkOrderNo("WO-20261128-30001");
        when(pickAppMapper.selectById(811L)).thenReturn(pickApp);

        ProductQcRecord qcRec = new ProductQcRecord();
        qcRec.setProductId(88L);
        qcRec.setQcNo("PQC2026112800001");
        when(pqcMapper.selectByProductId(88L)).thenReturn(Collections.singletonList(qcRec));

        OutboundDetail outDetail = new OutboundDetail();
        outDetail.setOutboundId(951L);
        outDetail.setBatchNo("PB-20261128-10001");
        when(outDetailMapper.selectByBatchNo("PB-20261128-10001")).thenReturn(Collections.singletonList(outDetail));

        OutboundDocument outDoc = new OutboundDocument();
        outDoc.setOutboundId(951L);
        outDoc.setOutboundNo("OUT2026112800001");
        outDoc.setCustomerName("上海石化设备有限公司");
        outDoc.setStatus("COMPLETED");
        when(outDocMapper.selectById(951L)).thenReturn(outDoc);

        // 执行完整追溯查询（零手工录入，自动推导6大节点）
        TraceResponse full = traceService.getFullTraceByProductId(88L);

        assertEquals("PB-20261128-10001", full.getBatchNo());
        assertEquals("BATCH-20261128-20001", full.getRawMaterialBatch());
        assertEquals(901L, full.getSupplierId());
        assertEquals("上海精工钢材有限公司", full.getSupplierName());
        assertEquals("INB2026112800001", full.getInboundDocNo());
        assertEquals("LL2026112800001", full.getPickDocNo());
        assertEquals("WO-20261128-30001", full.getWorkOrderNo());
        assertEquals("PQC2026112800001", full.getQcRecordNo());
        assertEquals("OUT2026112800001", full.getOutboundDocNo());
        assertEquals("上海石化设备有限公司", full.getCustomerName());

        // 验证 createTrace 不会再丢弃显式传入字段
        TraceRequest manualReq = new TraceRequest();
        manualReq.setProductId(88L);
        manualReq.setCustomerName("华东电力仪表集团");
        manualReq.setOutboundDocNo("OUT-CUSTOM-01");
        manualReq.setTraceData("{\"note\":\"verified\"}");
        traceService.createTrace(manualReq);

        ArgumentCaptor<TraceabilityChain> chainCaptor = ArgumentCaptor.forClass(TraceabilityChain.class);
        verify(chainMapper, atLeastOnce()).insert(chainCaptor.capture());
        TraceabilityChain lastSaved = chainCaptor.getAllValues().get(chainCaptor.getAllValues().size() - 1);
        assertEquals("华东电力仪表集团", lastSaved.getCustomerName());
        assertEquals("OUT-CUSTOM-01", lastSaved.getOutboundDocNo());
        assertEquals("{\"note\":\"verified\"}", lastSaved.getTraceData());
    }

    @Test
    void outboundCreateShouldAutoFillSalesOrderNoAndSyncTraceOnConfirm() {
        OutboundDocumentMapper docMapper = mock(OutboundDocumentMapper.class);
        OutboundDetailMapper detailMapper = mock(OutboundDetailMapper.class);
        PickDocumentMapper pickMapper = mock(PickDocumentMapper.class);
        InventoryService invService = mock(InventoryService.class);
        BasicDataCacheService cacheService = mock(BasicDataCacheService.class);
        TraceService traceService = mock(TraceService.class);

        Storage st = new Storage();
        st.setStorageId(1L);
        st.setStorageName("成品一号仓");
        when(cacheService.getStorage(1L)).thenReturn(st);

        Material mat = new Material();
        mat.setMaterialId(501L);
        mat.setMaterialName("Y-100耐震压力表");
        when(cacheService.getMaterialMap(any())).thenReturn(Collections.singletonMap(501L, mat));

        Location loc = new Location();
        loc.setLocationId(10L);
        loc.setStorageId(1L);
        loc.setLocationCode("LOC-FP-01");
        when(cacheService.getLocationMap(any())).thenReturn(Collections.singletonMap(10L, loc));

        OutboundDocument savedDoc = new OutboundDocument();
        savedDoc.setOutboundId(300L);
        savedDoc.setOutboundNo("OUT2026112899999");
        savedDoc.setOutboundType("SALE");
        savedDoc.setCustomerName("江苏精密机械制造厂");
        savedDoc.setStorageId(1L);
        savedDoc.setStatus("DRAFT");

        doAnswer(inv -> {
            OutboundDocument d = inv.getArgument(0);
            d.setOutboundId(300L);
            savedDoc.setSalesOrderNo(d.getSalesOrderNo());
            savedDoc.setOutboundNo(d.getOutboundNo());
            return 1;
        }).when(docMapper).insert(any(OutboundDocument.class));
        when(docMapper.selectById(300L)).thenReturn(savedDoc);
        when(docMapper.selectByIdForUpdate(300L)).thenReturn(savedDoc);

        OutboundDetail savedDetail = new OutboundDetail();
        savedDetail.setOutboundId(300L);
        savedDetail.setMaterialId(501L);
        savedDetail.setLocationId(10L);
        savedDetail.setBatchNo("PB-20261128-10001");
        savedDetail.setQuantity(new BigDecimal("2"));
        when(detailMapper.selectByOutboundId(300L)).thenReturn(Collections.singletonList(savedDetail));
        when(docMapper.updateStatusCas(300L, "DRAFT", "COMPLETED")).thenReturn(1);

        OutboundServiceImpl outboundService = new OutboundServiceImpl(
                docMapper, detailMapper, pickMapper, invService, cacheService);
        ReflectionTestUtils.setField(outboundService, "traceService", traceService);

        OutboundRequest req = new OutboundRequest();
        req.setOutboundType("SALE");
        req.setSalesOrderNo(""); // 留空自动生成
        req.setCustomerName("江苏精密机械制造厂");
        req.setStorageId(1L);
        req.setOperatorId(1L);
        OutboundItemRequest item = new OutboundItemRequest();
        item.setMaterialId(501L);
        item.setLocationId(10L);
        item.setBatchNo("PB-20261128-10001");
        item.setQuantity(new BigDecimal("2"));
        req.setDetails(Collections.singletonList(item));

        outboundService.create(req);
        assertNotNull(savedDoc.getSalesOrderNo());
        assertTrue(savedDoc.getSalesOrderNo().startsWith("SO-"));

        assertTrue(outboundService.confirm(300L));
        verify(traceService, times(1)).syncOnOutboundConfirmed(eq(savedDoc), anyList());
    }
}
