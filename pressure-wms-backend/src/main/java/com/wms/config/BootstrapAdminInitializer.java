package com.wms.config;

import com.wms.util.PasswordUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/** Explicit, one-time bootstrap. Uses a connection-scoped lock across application instances. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "wms.bootstrap.enabled", havingValue = "true")
public class BootstrapAdminInitializer implements ApplicationRunner {
    private final DataSource dataSource;
    @Value("${wms.bootstrap.username:admin}") private String username;
    @Value("${wms.bootstrap.password:}") private String password;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        initialize(username, password);
    }

    public void initialize(String name, String secret) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            try (Statement sql = connection.createStatement(); ResultSet lock = sql.executeQuery("SELECT GET_LOCK(CONCAT(DATABASE(),':bootstrap'),30)")) {
                if (!lock.next() || lock.getInt(1) != 1) throw new IllegalStateException("无法取得首次管理员初始化锁");
            }
            boolean original = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                try (Statement sql = connection.createStatement(); ResultSet users = sql.executeQuery("SELECT 1 FROM user LIMIT 1")) {
                    if (users.next()) { connection.rollback(); return; }
                }
                if (name == null || !name.matches("[A-Za-z0-9_.-]{3,50}") || secret == null || secret.length() < 12 || secret.length() > 128) {
                    throw new IllegalArgumentException("首次管理员用户名须为3至50位字母、数字或_.-，密码须为12至128位");
                }
                execute(connection, "INSERT INTO company(company_code,company_name) VALUES('WMS_BOOTSTRAP','默认企业') ON DUPLICATE KEY UPDATE company_code=company_code");
                execute(connection, "INSERT INTO department(company_id,dept_code,dept_name) SELECT company_id,'WMS_BOOTSTRAP','系统管理' FROM company WHERE company_code='WMS_BOOTSTRAP' ON DUPLICATE KEY UPDATE dept_code=dept_code");
                try (PreparedStatement insert = connection.prepareStatement("INSERT INTO user(username,password,real_name,employee_no,dept_id) SELECT ?,?,'系统管理员','WMS_BOOTSTRAP',dept_id FROM department WHERE dept_code='WMS_BOOTSTRAP'")) {
                    insert.setString(1, name);
                    insert.setString(2, PasswordUtils.encode(secret));
                    if (insert.executeUpdate() != 1) throw new IllegalStateException("首次管理员组织初始化失败");
                }
                try (PreparedStatement role = connection.prepareStatement("INSERT INTO user_role(user_id,role_id) SELECT u.user_id,r.role_id FROM user u JOIN role r ON r.role_code='admin' WHERE u.username=?")) {
                    role.setString(1, name);
                    if (role.executeUpdate() != 1) throw new IllegalStateException("管理员角色尚未初始化");
                }
                connection.commit();
            } catch (Exception failure) {
                connection.rollback();
                throw failure;
            } finally {
                connection.setAutoCommit(original);
                execute(connection, "DO RELEASE_LOCK(CONCAT(DATABASE(),':bootstrap'))");
            }
        }
    }

    private static void execute(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) { statement.execute(sql); }
    }
}
