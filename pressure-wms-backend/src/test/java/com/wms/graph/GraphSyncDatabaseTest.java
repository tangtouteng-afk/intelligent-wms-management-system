package com.wms.graph;

import com.wms.mapper.GraphSyncJobMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;

/** Real MySQL validation, restricted to a dedicated test schema and random test owner. */
@EnabledIfEnvironmentVariable(named = "WMS_MYSQL_TEST_PASSWORD", matches = ".+")
class GraphSyncDatabaseTest {
    private DriverManagerDataSource dataSource;
    private GraphSyncJobMapper jobs;
    private TransactionTemplate transaction;
    private long owner;
    @BeforeEach void setup() throws Exception {
        String password = System.getenv("WMS_MYSQL_TEST_PASSWORD");
        try (var connection = DriverManager.getConnection("jdbc:mysql://127.0.0.1:3306/?useSSL=false&allowPublicKeyRetrieval=true", "root", password);
             var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS wms_ai_practice43_test CHARACTER SET utf8mb4");
        }
        dataSource = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:3306/wms_ai_practice43_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", password);
        new ResourceDatabasePopulator(new ClassPathResource("graph-sync.sql")).execute(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        jobs = mapper();
        owner = 8_000_000_000_000L + new java.security.SecureRandom().nextInt(100_000_000);
    }
    @AfterEach void cleanup() {
        if (dataSource != null) new JdbcTemplate(dataSource).update("DELETE FROM kg_sync_job WHERE owner_user_id=?", owner);
    }
    @Test void actualSqlRollsBackAndPersistsVersionedRetryAcrossNewMapperInstances() throws Exception {
        transaction.executeWithoutResult(status -> { jobs.enqueue(owner, 9); status.setRollbackOnly(); });
        assertTrue(jobs.pendingIds(owner).isEmpty());
        jobs.enqueue(owner, 9); jobs.failed(owner, 9, 60);
        assertEquals(1, jobs.pending(owner).get(0).getAttempts());
        assertTrue(jobs.due().stream().noneMatch(j -> j.getOwnerUserId() == owner));
        jobs.enqueue(owner, 9);
        GraphSyncJob row = transaction.execute(status -> jobs.lock(owner, 9));
        assertNotNull(row); assertEquals(2, row.getRequestedVersion()); assertEquals(0, row.getAttempts());
        jobs.complete(owner, 9, 1); assertEquals(1, jobs.pendingIds(owner).size());
        jobs.complete(owner, 9, 2); assertTrue(jobs.pendingIds(owner).isEmpty());
        jobs.enqueue(owner, 9);
        assertEquals(3, mapper().pending(owner).get(0).getRequestedVersion());
        assertTrue(mapper().pending(owner + 1).isEmpty());
    }
    private GraphSyncJobMapper mapper() throws Exception {
        var configuration = new org.apache.ibatis.session.Configuration();
        configuration.setMapUnderscoreToCamelCase(true); configuration.addMapper(GraphSyncJobMapper.class);
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean(); factory.setDataSource(dataSource); factory.setConfiguration(configuration);
        return new SqlSessionTemplate(factory.getObject()).getMapper(GraphSyncJobMapper.class);
    }
}
