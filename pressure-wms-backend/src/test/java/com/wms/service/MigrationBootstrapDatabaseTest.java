package com.wms.service;

import com.wms.config.BootstrapAdminInitializer;
import com.wms.util.PasswordUtils;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="WMS_REPAIR_TEST_PORT",matches="[0-9]+")
class MigrationBootstrapDatabaseTest {
    @Test
    void missingJavaV10AfterV11CanBeRecoveredWithoutGloballyDisablingValidation(@org.junit.jupiter.api.io.TempDir java.nio.file.Path sqlOnly) throws Exception {
        String schema="wms_v10_recovery_test_"+UUID.randomUUID().toString().replace("-","");
        var ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:"+Integer.parseInt(System.getenv("WMS_REPAIR_TEST_PORT"))+"/"+schema
                +"?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&allowMultiQueries=true","root",System.getenv("WMS_REPAIR_TEST_PASSWORD"));
        for(String file:java.util.List.of("V1__init_core_schema.sql","V2__business_loop_v1.sql","V3__init_permission.sql","V4__stage2_ai_tables.sql","V5__count_permissions.sql","V6__finished_product_receipt.sql","V7__count_measurement.sql","V11__integration_write_permission.sql")) {
            try(var resource=getClass().getResourceAsStream("/db/migration/"+file)) {
                assertNotNull(resource); java.nio.file.Files.copy(resource,sqlOnly.resolve(file));
            }
        }
        Flyway.configure().dataSource(ds).locations("filesystem:"+sqlOnly.toAbsolutePath())
                .javaMigrations(new db.migration.V8__seed_role_defaults_once(),new db.migration.V9__normalize_inventory_batches()).load().migrate();
        var jdbc=new JdbcTemplate(ds);
        assertEquals("11",jdbc.queryForObject("SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1",String.class));
        assertThrows(org.flywaydb.core.api.exception.FlywayValidateException.class,()->Flyway.configure().dataSource(ds).load().validate());
        var result=Flyway.configure().dataSource(ds).outOfOrder(true).target("10").load().migrate();
        assertEquals(1,result.migrationsExecuted);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version='10' AND success=1",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version IN('12','13')",Integer.class));
        Flyway.configure().dataSource(ds).target("11").load().validate();
        Flyway.configure().dataSource(ds).load().migrate();
        Flyway.configure().dataSource(ds).load().validate();
        assertEquals("16",jdbc.queryForObject("SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1",String.class));
    }

    @Test
    void upgradeMergesLegacyBalancesAndBootstrapCreatesExactlyOneAdminWithoutResettingPassword() throws Exception {
        String schema="wms_upgrade_test_"+UUID.randomUUID().toString().replace("-","");
        var ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:"+Integer.parseInt(System.getenv("WMS_REPAIR_TEST_PORT"))+"/"+schema
                +"?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&allowMultiQueries=true","root",System.getenv("WMS_REPAIR_TEST_PASSWORD"));
        var jdbc=new JdbcTemplate(ds);
        Flyway.configure().dataSource(ds).target("8").load().migrate();
        jdbc.update("INSERT INTO company(company_id,company_code,company_name) VALUES(10,'LEGACY','Legacy')");
        jdbc.update("INSERT INTO warehouse(warehouse_id,company_id,warehouse_code,warehouse_name) VALUES(10,10,'W10','Legacy')");
        jdbc.update("INSERT INTO storage(storage_id,warehouse_id,storage_code,storage_name,storage_type) VALUES(10,10,'S10','Legacy','RM')");
        jdbc.update("INSERT INTO location(location_id,storage_id,location_code,location_name) VALUES(10,10,'L10','Legacy')");
        jdbc.update("INSERT INTO material(material_id,material_code,material_name,category,unit) VALUES(10,'M10','Legacy','RM','ea')");
        jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity,locked_quantity) VALUES(10,10,NULL,3,1),(10,10,NULL,5,2),(10,10,'',7,3)");
        Flyway.configure().dataSource(ds).load().migrate();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM inventory",Integer.class));
        assertEquals(15,jdbc.queryForObject("SELECT quantity FROM inventory",Integer.class));
        assertEquals(6,jdbc.queryForObject("SELECT locked_quantity FROM inventory",Integer.class));
        assertEquals("",jdbc.queryForObject("SELECT batch_no FROM inventory",String.class));
        assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity) VALUES(10,10,'',1)"));
        assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("INSERT INTO inventory(material_id,location_id,batch_no,quantity) VALUES(10,10,NULL,1)"));
        var bootstrap=new BootstrapAdminInitializer(ds);
        assertThrows(IllegalArgumentException.class,()->bootstrap.initialize("admin","short"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM user",Integer.class));
        bootstrap.initialize("first_admin","one-time-test-secret");
        bootstrap.initialize("second_admin","another-test-secret");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user",Integer.class));
        String hash=jdbc.queryForObject("SELECT password FROM user WHERE username='first_admin'",String.class);
        assertTrue(PasswordUtils.matches("one-time-test-secret",hash));
        bootstrap.initialize("first_admin","changed-test-secret");
        assertEquals(hash,jdbc.queryForObject("SELECT password FROM user WHERE username='first_admin'",String.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user_role ur JOIN role r ON ur.role_id=r.role_id WHERE r.role_code='admin'",Integer.class));
        // Revalidation and restart migration must leave data and permissions untouched.
        Flyway.configure().dataSource(ds).load().migrate();
        assertEquals(15,jdbc.queryForObject("SELECT quantity FROM inventory",Integer.class));
    }
}
