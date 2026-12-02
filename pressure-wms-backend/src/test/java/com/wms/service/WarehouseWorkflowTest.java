package com.wms.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.wms.util.PasswordUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "WMS_REPAIR_TEST_PORT", matches = "[0-9]+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"face.engine.mode=mock", "rag.embedding.mode=hash", "rag.chat.mode=mock",
                "graph.enabled=false", "wms.bootstrap.enabled=false"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WarehouseWorkflowTest {
    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry properties) {
        String schema = "wms_repair_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = "jdbc:mysql://127.0.0.1:" + Integer.parseInt(System.getenv("WMS_REPAIR_TEST_PORT"))
                + "/" + schema + "?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&allowMultiQueries=true";
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.password", () -> System.getenv("WMS_REPAIR_TEST_PASSWORD"));
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired TestRestTemplate http;
    @Autowired com.wms.mapper.PickApplicationMapper applications;
    private String admin;
    private String employee;

    @BeforeAll
    void prepare() {
        jdbc.update("INSERT INTO company(company_id,company_code,company_name) VALUES (1,'C','Test')");
        jdbc.update("INSERT INTO department(dept_id,company_id,dept_code,dept_name) VALUES (1,1,'D','Test')");
        admin = createUser(1, "admin");
        employee = createUser(2, "employee");
        jdbc.update("INSERT INTO warehouse(warehouse_id,company_id,warehouse_code,warehouse_name) VALUES (1,1,'W','Test')");
        jdbc.update("INSERT INTO storage(storage_id,warehouse_id,storage_code,storage_name,storage_type) VALUES (1,1,'S','Test','FG')");
        jdbc.update("INSERT INTO location(location_id,storage_id,location_code,location_name) VALUES (1,1,'L','Test')");
        jdbc.update("INSERT INTO material(material_id,material_code,material_name,category,unit) VALUES (1,'M','Gauge','FG','ea')");
    }

    private String createUser(long id, String role) {
        String password = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO user(user_id,username,password,real_name,employee_no,dept_id) VALUES (?,?,?,?,?,1)",
                id, role, PasswordUtils.encode(password), role, role);
        jdbc.update("INSERT INTO user_role(user_id,role_id) SELECT ?,role_id FROM role WHERE role_code=?", id, role);
        JsonNode login = request(HttpMethod.POST, "/user/login", null, Map.of("username", role, "password", password));
        success(login);
        return login.at("/data/token").asText();
    }

    @Test
    void readerCanQueryButCannotCompleteCount() {
        success(request(HttpMethod.GET, "/count/page", employee, null));
        assertEquals(403, request(HttpMethod.POST, "/count/complete/1", employee, null).path("code").asInt());
    }

    @Test
    void roleRemovalAndAccountDisableTakeEffectInAnExistingSession() {
        jdbc.update("INSERT INTO role(role_code,role_name) VALUES('repair_reader','Repair reader')");
        jdbc.update("INSERT INTO role_permission(role_id,perm_id) SELECT r.role_id,p.perm_id FROM role r,permission p WHERE r.role_code='repair_reader' AND p.perm_code='inventory:stock:query'");
        String cookie = createUser(3, "repair_reader");
        success(request(HttpMethod.GET, "/count/page", cookie, null));
        jdbc.update("DELETE rp FROM role_permission rp JOIN role r ON r.role_id=rp.role_id WHERE r.role_code='repair_reader'");
        assertEquals(403, request(HttpMethod.GET, "/count/page", cookie, null).path("code").asInt());
        jdbc.update("UPDATE user SET status=0 WHERE user_id=3");
        assertEquals(401, request(HttpMethod.GET, "/user/info", cookie, null).path("code").asInt());
    }

    @Test
    void serialEntersStockOnlyWhenItsReceiptPostsAndOnlyOnce() throws Exception {
        JsonNode product = request(HttpMethod.POST, "/product/create", admin,
                Map.of("materialId", 1, "serialNo", "SN1", "productionBatchNo", "PB1"));
        success(product);
        assertEquals("REGISTERED", product.at("/data/status").asText());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory WHERE batch_no='PB1'", Integer.class));
        var receipt = Map.of("document", Map.of("storageId", 1, "inboundType", "PRODUCTION"),
                "details", List.of(Map.of("materialId", 1, "locationId", 1, "quantity", 1, "batchNo", "PB1", "serialNos", List.of("SN1"))));
        JsonNode created = request(HttpMethod.POST, "/inbound/create", admin, receipt);
        success(created);
        long id = created.path("data").asLong();
        assertNotEquals(200, request(HttpMethod.POST, "/inbound/create", admin, receipt).path("code").asInt());
        JsonNode detail = request(HttpMethod.GET, "/inbound/detail/" + id, admin, null);
        success(detail);
        assertEquals("SN1", detail.at("/data/details/0/serialNos/0").asText());
        long line = detail.at("/data/details/0/detailId").asLong();
        success(request(HttpMethod.POST, "/inbound/submit-qc/" + id, admin, null));
        success(request(HttpMethod.POST, "/inbound/execute-qc/" + id, admin, List.of(
                Map.of("inboundDetailId", line, "sampleQuantity", 1, "defectQuantity", 0, "qcResult", "PASS"))));
        exactlyOneSucceeds(() -> request(HttpMethod.POST, "/inbound/store/" + id, admin, null));
        assertEquals("IN_STOCK", jdbc.queryForObject("SELECT status FROM finished_product WHERE serial_no='SN1'", String.class));
        assertEquals(1, jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='PB1'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_transaction WHERE reference_type='INBOUND' AND reference_id=?", Integer.class, id));
        JsonNode outbound = request(HttpMethod.POST, "/outbound/create", admin, Map.of("storageId", 1, "outboundType", "SALE",
                "details", List.of(Map.of("materialId", 1, "locationId", 1, "quantity", 1, "batchNo", "PB1",
                        "productIds", List.of(product.at("/data/productId").asLong())))));
        success(outbound);
        success(request(HttpMethod.PUT, "/outbound/" + outbound.at("/data/outboundId").asLong() + "/status?status=COMPLETED", admin, null));
        assertEquals("OUTBOUND", jdbc.queryForObject("SELECT status FROM finished_product WHERE serial_no='SN1'", String.class));
        assertEquals(0, jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='PB1'", Integer.class));
    }

    private void exactlyOneSucceeds(Callable<JsonNode> action) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        Callable<Integer> worker = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return action.call().path("code").asInt();
        };
        try {
            var first = pool.submit(worker);
            var second = pool.submit(worker);
            assertEquals(1, List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS))
                    .stream().filter(code -> code == 200).count());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentReturnsCannotExceedIssuedQuantity() throws Exception {
        jdbc.update("INSERT INTO pick_application(application_id,application_no,work_order_no,applicant_id,dept_id,expected_pick_date,status) VALUES(50,'A50','W50',1,1,CURDATE(),'COMPLETED')");
        jdbc.update("INSERT INTO pick_document(pick_id,pick_no,application_id,storage_id,operator_id,pick_date,total_quantity,status) VALUES(50,'P50',50,1,1,NOW(),5,'COMPLETED')");
        jdbc.update("INSERT INTO pick_detail(detail_id,pick_id,material_id,location_id,batch_no,planned_quantity,actual_quantity,check_status) VALUES(50,50,1,1,'RETURN50',5,5,'PASS')");
        var body = Map.of("reason", "剩余退回", "items", List.of(Map.of("detailId", 50, "returnQuantity", 4)));
        exactlyOneSucceeds(() -> request(HttpMethod.POST, "/pick/document/50/return", admin, body));
        assertEquals(4, jdbc.queryForObject("SELECT returned_quantity FROM pick_detail WHERE detail_id=50", Integer.class));
        assertEquals(4, jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='RETURN50'", Integer.class));
    }

    @Test
    void unmeasuredStockNeedsAnExplicitCountAndChangedStockNeedsRecount() {
        var count = Map.of("count", Map.of("countType", "SPOT", "storageId", 1),
                "details", List.of(Map.of("materialId", 1, "locationId", 1, "batchNo", "COUNT1")));
        JsonNode doc = request(HttpMethod.POST, "/count/create", admin, count);
        success(doc);
        long id = doc.path("data").asLong();
        success(request(HttpMethod.POST, "/count/start/" + id, admin, null));
        assertNotEquals(200, request(HttpMethod.POST, "/count/complete/" + id, admin, null).path("code").asInt());
        Long line = jdbc.queryForObject("SELECT detail_id FROM count_detail WHERE count_id=?", Long.class, id);
        var measurement = List.of(Map.of("detailId", line, "actualQuantity", 4));
        success(request(HttpMethod.POST, "/count/input-actual/" + id, admin, measurement));
        assertNotEquals(200, request(HttpMethod.POST, "/count/complete/" + id, admin, null).path("code").asInt());
        jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity) VALUES(1,1,'COUNT1',2)");
        assertNotEquals(200, request(HttpMethod.POST, "/count/review/" + id + "?reviewStatus=PASS", admin, null).path("code").asInt());
        success(request(HttpMethod.POST, "/count/input-actual/" + id, admin, measurement));
        success(request(HttpMethod.POST, "/count/review/" + id + "?reviewStatus=PASS", admin, null));
        assertEquals(4, jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='COUNT1'", Integer.class));
    }

    @Test
    void salesCannotUseAnUnrelatedPickToSkipStockAndPickSourceCanOnlyBeUsedOnce() throws Exception {
        jdbc.update("INSERT INTO pick_application(application_id,application_no,work_order_no,applicant_id,dept_id,expected_pick_date,status) VALUES(150,'A150','W150',1,1,CURDATE(),'COMPLETED')");
        jdbc.update("INSERT INTO pick_document(pick_id,pick_no,application_id,storage_id,operator_id,pick_date,total_quantity,status) VALUES(150,'P150',150,1,1,NOW(),2,'COMPLETED')");
        jdbc.update("INSERT INTO pick_detail(pick_id,material_id,location_id,batch_no,planned_quantity,actual_quantity,check_status) VALUES(150,1,1,'SOURCE150',2,2,'PASS')");
        jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity) VALUES(1,1,'SOURCE150',8)");
        var body = new java.util.HashMap<String,Object>(outboundBody("SOURCE150", 2));
        body.put("pickId", 150);
        assertNotEquals(200, request(HttpMethod.POST, "/outbound/create", admin, body).path("code").asInt());
        body.put("outboundType", "PICK");
        body.put("details", List.of(Map.of("materialId",1,"locationId",1,"batchNo","SOURCE150","quantity",3)));
        JsonNode mismatch = request(HttpMethod.POST, "/outbound/create", admin, body);
        success(mismatch);
        assertNotEquals(200, request(HttpMethod.PUT, "/outbound/" + mismatch.at("/data/outboundId").asLong() + "/confirm", admin, null).path("code").asInt());
        body.put("details", outboundBody("SOURCE150",2).get("details"));
        JsonNode first = request(HttpMethod.POST, "/outbound/create", admin, body);
        JsonNode second = request(HttpMethod.POST, "/outbound/create", admin, body);
        success(first); success(second);
        var pool = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        try {
            var a = pool.submit(() -> { barrier.await(); return request(HttpMethod.PUT,"/outbound/"+first.at("/data/outboundId").asLong()+"/confirm",admin,null).path("code").asInt(); });
            var b = pool.submit(() -> { barrier.await(); return request(HttpMethod.PUT,"/outbound/"+second.at("/data/outboundId").asLong()+"/confirm",admin,null).path("code").asInt(); });
            assertEquals(1, List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)).stream().filter(code -> code==200).count());
        } finally { pool.shutdownNow(); }
        assertEquals(8,jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='SOURCE150'",Integer.class));
    }

    @Test
    void concurrentEditAndConfirmNeverReopensACompletedOutboundOrDeductsTwice() throws Exception {
        jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity) VALUES(1,1,'EDIT160',10)");
        JsonNode created=request(HttpMethod.POST,"/outbound/create",admin,outboundBody("EDIT160",1));
        success(created);
        long id=created.at("/data/outboundId").asLong();
        var edit=new java.util.HashMap<String,Object>(outboundBody("EDIT160",2)); edit.put("outboundId",id);
        var pool=Executors.newFixedThreadPool(2); var barrier=new CyclicBarrier(2);
        try {
            var a=pool.submit(() -> {barrier.await(); return request(HttpMethod.PUT,"/outbound/update",admin,edit);});
            var b=pool.submit(() -> {barrier.await(); return request(HttpMethod.PUT,"/outbound/"+id+"/confirm",admin,null);});
            a.get(15,TimeUnit.SECONDS); success(b.get(15,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();}
        assertEquals("COMPLETED",jdbc.queryForObject("SELECT status FROM outbound_document WHERE outbound_id=?",String.class,id));
        assertNotEquals(200,request(HttpMethod.PUT,"/outbound/"+id+"/confirm",admin,null).path("code").asInt());
        assertNotEquals(200,request(HttpMethod.PUT,"/outbound/update",admin,edit).path("code").asInt());
        assertNotEquals(200,request(HttpMethod.DELETE,"/outbound/"+id,admin,null).path("code").asInt());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM inventory_transaction WHERE reference_type='OUTBOUND' AND reference_id=?",Integer.class,id));
        assertEquals(10,jdbc.queryForObject("SELECT quantity FROM inventory WHERE batch_no='EDIT160'",Integer.class)
                + jdbc.queryForObject("SELECT total_quantity FROM outbound_document WHERE outbound_id=?",Integer.class,id));
    }

    @Test
    void serialCannotBeShippedFromAnotherLocationAndInspectionHistoryCannotBeDeleted() {
        jdbc.update("INSERT INTO location(location_id,storage_id,location_code,location_name) VALUES(170,1,'L170','Other')");
        jdbc.update("INSERT INTO inbound_document(inbound_id,inbound_no,inbound_type,storage_id,operator_id,inbound_date,total_quantity,status) VALUES(170,'IN170','PRODUCTION',1,1,NOW(),1,'STORED')");
        jdbc.update("INSERT INTO inbound_detail(detail_id,inbound_id,material_id,location_id,batch_no,quantity) VALUES(170,170,1,1,'SERIAL170',1)");
        jdbc.update("INSERT INTO finished_product(product_id,material_id,serial_no,thread_spec,range_min,range_max,accuracy_class,production_batch_no,status,inbound_detail_id) VALUES(170,1,'SN170','M20',0,1.6,1.6,'SERIAL170','IN_STOCK',170)");
        var wrong=Map.of("storageId",1,"outboundType","SALE","details",List.of(Map.of("materialId",1,"locationId",170,"batchNo","SERIAL170","quantity",1,"productIds",List.of(170))));
        assertNotEquals(200,request(HttpMethod.POST,"/outbound/create",admin,wrong).path("code").asInt());
        var correct=Map.of("storageId",1,"outboundType","SALE","details",List.of(Map.of("materialId",1,"locationId",1,"batchNo","SERIAL170","quantity",1,"productIds",List.of(170))));
        JsonNode created=request(HttpMethod.POST,"/outbound/create",admin,correct); success(created);
        jdbc.update("UPDATE inbound_detail SET location_id=170 WHERE detail_id=170");
        assertNotEquals(200,request(HttpMethod.PUT,"/outbound/"+created.at("/data/outboundId").asLong()+"/confirm",admin,null).path("code").asInt());
        success(request(HttpMethod.POST,"/product/qc",admin,Map.of("productId",170,"qcResult","PASS","rawData","original measurement")));
        long qc=jdbc.queryForObject("SELECT qc_id FROM product_qc_record WHERE product_id=170",Long.class);
        assertNotEquals(200,request(HttpMethod.DELETE,"/product/qc/"+qc,admin,null).path("code").asInt());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM product_qc_record WHERE qc_id=?",Integer.class,qc));
    }

    @Test
    void readOnlyEmployeeCannotWriteEitherIntegrationLog() {
        for(String system:List.of("erp","mes")) {
            assertEquals(403,request(HttpMethod.POST,"/product/"+system+"-log",employee,Map.of()).path("code").asInt());
            assertEquals(403,request(HttpMethod.PUT,"/product/"+system+"-log/1/status?syncStatus=SUCCESS",employee,null).path("code").asInt());
        }
    }

    @Test
    void concurrentEmptyBatchReceiptsShareOneBalance() throws Exception {
        // Two unrelated references deliberately race the first balance insert.
        var pool=Executors.newFixedThreadPool(2); var barrier=new CyclicBarrier(2);
        try {
            Callable<JsonNode> operation=() -> {barrier.await(); return request(HttpMethod.POST,"/inventory/inbound?materialId=1&locationId=1&batchNo=&quantity=3&referenceType=TEST&referenceId=180&operatorId=1",admin,null);};
            var a=pool.submit(operation); var b=pool.submit(operation);
            success(a.get(15,TimeUnit.SECONDS));success(b.get(15,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();}
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM inventory WHERE material_id=1 AND location_id=1 AND batch_no=''",Integer.class));
        assertEquals(6,jdbc.queryForObject("SELECT quantity FROM inventory WHERE material_id=1 AND location_id=1 AND batch_no=''",Integer.class));
    }

    private Map<String,Object> outboundBody(String batch,int quantity) {
        return Map.of("storageId",1,"outboundType","SALE","details",List.of(Map.of("materialId",1,"locationId",1,"batchNo",batch,"quantity",quantity)));
    }

    @Test
    void generatedReceiptUsesTheChosenActiveWarehouseAndTheAuthenticatedOperator() {
        jdbc.update("INSERT INTO storage(storage_id,warehouse_id,storage_code,storage_name,storage_type,status) VALUES(410,1,'S410','Chosen warehouse','RM',1),(411,1,'S411','Disabled warehouse','RM',0),(412,1,'S412','No active location','RM',1)");
        jdbc.update("INSERT INTO location(location_id,storage_id,location_code,location_name,status) VALUES(4100,410,'L4100','Disabled',0),(4101,410,'L4101','Active',1),(4120,412,'L4120','Disabled',0)");
        jdbc.update("INSERT INTO supplier(supplier_id,supplier_code,supplier_name) VALUES(410,'SUP410','Test supplier')");
        jdbc.update("INSERT INTO purchase_order(po_id,po_no,supplier_id,order_date,status,created_by) VALUES(410,'PO410',410,CURDATE(),'APPROVED',1)");
        jdbc.update("INSERT INTO purchase_order_detail(detail_id,po_id,material_id,quantity,unit_price,amount) VALUES(4100,410,1,3,2,6)");
        for (int storage : List.of(411, 412, 99999)) {
            assertEquals(400, request(HttpMethod.POST, "/purchase-order/generate-inbound/410?storageId=" + storage, admin, null).path("code").asInt());
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inbound_document WHERE po_id=410", Integer.class));
        JsonNode created = request(HttpMethod.POST, "/purchase-order/generate-inbound/410?storageId=410&operatorId=99999", admin, null);
        success(created);
        long id = created.path("data").asLong();
        assertEquals(410, jdbc.queryForObject("SELECT storage_id FROM inbound_document WHERE inbound_id=?", Integer.class, id));
        assertEquals(1, jdbc.queryForObject("SELECT operator_id FROM inbound_document WHERE inbound_id=?", Integer.class, id));
        assertEquals(4101, jdbc.queryForObject("SELECT location_id FROM inbound_detail WHERE inbound_id=?", Integer.class, id));
    }

    @Test
    void duplicatePickSubmissionsCannotReplayAfterApprovalOrOverwriteApprovalFields() throws Exception {
        jdbc.update("INSERT INTO pick_application(application_id,application_no,material_id,requested_quantity,work_order_no,applicant_id,dept_id,approver_id,expected_pick_date,status,remark) VALUES(430,'PA430',1,5,'WO430',2,1,1,CURDATE(),'DRAFT','source remark')");
        exactlyOneSucceeds(() -> request(HttpMethod.PUT, "/pick/application/430/submit", employee, null));
        success(request(HttpMethod.PUT, "/pick/application/430/approve", admin, null));
        assertEquals(400, request(HttpMethod.PUT, "/pick/application/430/submit", employee, null).path("code").asInt());
        assertEquals(0, applications.updateStatusCas(430L, "DRAFT", "SUBMITTED"));
        assertEquals("APPROVED", jdbc.queryForObject("SELECT status FROM pick_application WHERE application_id=430", String.class));
        assertEquals(1, jdbc.queryForObject("SELECT approved_by FROM pick_application WHERE application_id=430", Integer.class));
        assertEquals("source remark", jdbc.queryForObject("SELECT remark FROM pick_application WHERE application_id=430", String.class));
    }

    @Test
    void historicalListsPageAllRecordsWithoutDuplicatesWhenTimestampsAreEqual() {
        jdbc.update("INSERT INTO material(material_id,material_code,material_name,category,unit) VALUES(420,'M420','Paged material','RM','ea')");
        jdbc.update("INSERT INTO location(location_id,storage_id,location_code,location_name) VALUES(4201,1,'L4201','Paged location')");
        var batches = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 65; i++) batches.add(new Object[]{"PAGE420-" + i});
        jdbc.batchUpdate("INSERT INTO inventory(material_id,location_id,batch_no,quantity,updated_time) VALUES(420,4201,?,1,'2026-01-01 00:00:00')", batches);
        jdbc.batchUpdate("INSERT INTO inventory_transaction(material_id,location_id,batch_no,transaction_type,quantity,before_quantity,after_quantity,reference_type,reference_id,operator_id,transaction_time) VALUES(420,4201,?,'IN',1,0,1,'TEST',420,1,'2026-01-01 00:00:00')", batches);
        jdbc.batchUpdate("INSERT INTO batch_relationship(parent_batch_no,child_batch_no,material_id,relation_type,quantity,created_time) VALUES(?,'RAW420',420,'PRODUCTION',1,'2026-01-01 00:00:00')", batches);
        for (var endpoint : Map.of("/inventory/transactions?materialId=420", "transactionId",
                "/inventory/list?locationId=4201", "inventoryId",
                "/trace/batch-relationship/list?parentBatchNo=PAGE420-", "relationId").entrySet()) {
            var seen = new java.util.HashSet<Long>();
            long previous = Long.MAX_VALUE;
            for (int page = 1; page <= 7; page++) {
                JsonNode response = request(HttpMethod.GET, endpoint.getKey() + "&page=" + page + "&size=10", admin, null);
                success(response);
                assertEquals(65, response.at("/data/total").asInt());
                assertEquals(page == 7 ? 5 : 10, response.at("/data/rows").size());
                for (JsonNode row : response.at("/data/rows")) {
                    long id = row.path(endpoint.getValue()).asLong();
                    assertTrue(id < previous, "Equal timestamps need a stable ID order");
                    assertTrue(seen.add(id), "A record must not repeat across pages");
                    previous = id;
                }
            }
            assertEquals(65, seen.size());
        }
    }

    @Test
    void warningConfigurationIsReadableButNotWritableByAnEmployee() {
        jdbc.update("INSERT INTO material(material_id,material_code,material_name,category,unit) VALUES(260,'WARN260','Warning material','RM','ea')");
        var body = new java.util.HashMap<String, Object>(Map.of("materialId", 260, "warnType", "BOTH", "minThreshold", 0, "maxThreshold", 10));
        success(request(HttpMethod.GET, "/inventory/warning-configs", employee, null));
        assertEquals(403, request(HttpMethod.POST, "/inventory/warning-config", employee, body).path("code").asInt());
        success(request(HttpMethod.POST, "/inventory/warning-config", admin, body));
        long id = jdbc.queryForObject("SELECT config_id FROM inventory_warning_config WHERE material_id=260", Long.class);
        body.put("configId", id); body.put("isEnabled", 0);
        assertEquals(403, request(HttpMethod.PUT, "/inventory/warning-config", employee, body).path("code").asInt());
        assertEquals(1, jdbc.queryForObject("SELECT is_enabled FROM inventory_warning_config WHERE config_id=?", Integer.class, id));
        success(request(HttpMethod.PUT, "/inventory/warning-config", admin, body));
        assertEquals(0, jdbc.queryForObject("SELECT is_enabled FROM inventory_warning_config WHERE config_id=?", Integer.class, id));
    }

    @Test
    void materialAndProductOptionsRemainSearchableAndPageableBeyondTwoHundredRecords() {
        var materials = new java.util.ArrayList<Object[]>();
        var products = new java.util.ArrayList<Object[]>();
        for (int i = 0; i < 235; i++) {
            materials.add(new Object[]{10000 + i, "OPT-M-" + i, "Option material " + i});
            products.add(new Object[]{10000 + i, i < 230 ? 1 : 10001, "OPT-SN-" + i});
        }
        jdbc.batchUpdate("INSERT INTO material(material_id,material_code,material_name,category,unit) VALUES(?,?,?,'FG','ea')", materials);
        jdbc.batchUpdate("INSERT INTO finished_product(product_id,material_id,serial_no,thread_spec,range_min,range_max,accuracy_class,production_batch_no,status) VALUES(?,?,?,'M20',0,1.6,1.6,'OPTION-PAGE','REGISTERED')", products);
        JsonNode material = request(HttpMethod.GET, "/material/page?keyword=OPT-M-234&pageNum=1&pageSize=30", admin, null);
        success(material);
        assertEquals(1, material.at("/data/total").asInt());
        assertEquals(10234, material.at("/data/rows/0/materialId").asInt());
        JsonNode lastPage = request(HttpMethod.GET, "/product/page?materialId=1&productionBatchNo=OPTION-PAGE&pageNum=8&pageSize=30", admin, null);
        success(lastPage);
        assertEquals(230, lastPage.at("/data/total").asInt());
        assertEquals(20, lastPage.at("/data/rows").size());
        JsonNode filtered = request(HttpMethod.GET, "/product/page?materialId=10001&productionBatchNo=OPTION-PAGE&pageSize=30", admin, null);
        success(filtered);
        assertEquals(5, filtered.at("/data/total").asInt());
        assertEquals(5, filtered.at("/data/rows").size());
        filtered.at("/data/rows").forEach(row -> assertEquals(10001, row.path("materialId").asInt()));
    }

    @Test
    void currentStorekeeperRoleCanOwnAMaterial() {
        createUser(200,"storekeeper");
        JsonNode material=request(HttpMethod.POST,"/material/create",admin,Map.of("materialCode","M200","materialName","Managed material","category","RM","unit","ea","isBatchManaged",1,"status",1,"managerId",200));
        success(material);
        assertEquals(200,material.at("/data/managerId").asInt());
    }

    @Test
    void purchaseApprovalCannotOverwriteConcurrentClosure() throws Exception {
        jdbc.update("INSERT INTO supplier(supplier_id,supplier_code,supplier_name) VALUES(190,'S190','Test supplier')");
        jdbc.update("INSERT INTO purchase_order(po_id,po_no,supplier_id,order_date,status,created_by) VALUES(190,'PO190',190,CURDATE(),'SUBMITTED',1)");
        var pool=Executors.newFixedThreadPool(2);var barrier=new CyclicBarrier(2);
        try {
            var a=pool.submit(() -> {barrier.await();return request(HttpMethod.POST,"/purchase-order/approve/190",admin,null);});
            var b=pool.submit(() -> {barrier.await();return request(HttpMethod.POST,"/purchase-order/cancel/190",admin,null);});
            a.get(15,TimeUnit.SECONDS);success(b.get(15,TimeUnit.SECONDS));
        } finally {pool.shutdownNow();}
        assertEquals("CLOSED",jdbc.queryForObject("SELECT status FROM purchase_order WHERE po_id=190",String.class));
        assertNotEquals(200,request(HttpMethod.POST,"/purchase-order/approve/190",admin,null).path("code").asInt());
    }

    private JsonNode request(HttpMethod verb, String path, String session, Object body) {
        HttpHeaders headers = new HttpHeaders();
        if (session != null) headers.add(HttpHeaders.COOKIE, "JSESSIONID=" + session);
        return http.exchange("/api" + path, verb, new HttpEntity<>(body, headers), JsonNode.class).getBody();
    }

    private void success(JsonNode response) {
        assertNotNull(response);
        assertEquals(200, response.path("code").asInt(), () -> response.path("message").asText());
    }
}
