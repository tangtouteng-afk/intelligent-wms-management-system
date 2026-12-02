import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Local development recovery only. Default is read-only; --repair requires a successful backup. */
public class FlywayV10Recovery {
    private static final String URL = "jdbc:mysql://127.0.0.1:3306/wms_ai?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai";

    public static void main(String[] args) throws Exception {
        Properties secrets = new Properties();
        Path workspace = Path.of("").toAbsolutePath();
        Path config = workspace.resolve("pressure-wms-backend/src/main/resources/local-secrets.properties");
        try (var reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) { secrets.load(reader); }
        String password = System.getenv().getOrDefault("WMS_DB_PASSWORD", secrets.getProperty("WMS_DB_PASSWORD", ""));
        String user = System.getenv().getOrDefault("WMS_DB_USERNAME", "root");
        if (password.isEmpty()) throw new IllegalStateException("Missing local database credentials; no changes made");
        Flyway recovery = Flyway.configure().dataSource(URL, user, password).locations("classpath:db/migration").outOfOrder(true).load();
        try (Connection connection = DriverManager.getConnection(URL, user, password)) {
            connection.setReadOnly(true);
            try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("SELECT version,description,success FROM flyway_schema_history ORDER BY installed_rank")) {
                while (rows.next()) System.out.println(rows.getString(1) + " | " + rows.getString(2) + " | success=" + rows.getBoolean(3));
            }
        }
        MigrationInfo[] pending = recovery.info().pending();
        System.out.println("Pending versions: " + Arrays.stream(pending).map(m -> m.getVersion().toString()).toList());
        if (args.length == 0 || !"--repair".equals(args[0])) { System.out.println("Read-only inspection complete"); return; }
        if (pending.length == 0) {
            Flyway.configure().dataSource(URL, user, password).locations("classpath:db/migration").load().validate();
            System.out.println("All migrations already applied and validated; no database changes made.");
            return;
        }
        Set<String> pendingVersions = new HashSet<>(Arrays.stream(pending).map(m -> m.getVersion().toString()).toList());
        if (!pendingVersions.contains("10") || !Set.of("10", "12", "13").containsAll(pendingVersions)) {
            throw new IllegalStateException("Unexpected migration history; refusing automatic recovery");
        }
        Path backupDirectory = workspace.resolve("private_data/migration-backups");
        Files.createDirectories(backupDirectory);
        String timestamp = ZonedDateTime.now(ZoneId.of("Asia/Shanghai")).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path backup = backupDirectory.resolve("wms_ai-before-v10-" + timestamp + ".sql");
        ProcessBuilder dump = new ProcessBuilder("C:/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe",
                "--host=127.0.0.1", "--port=3306", "--user=" + user, "--single-transaction", "--routines", "--triggers", "--events",
                "--hex-blob", "--no-tablespaces", "--set-gtid-purged=OFF", "--result-file=" + backup, "wms_ai");
        dump.environment().put("MYSQL_PWD", password);
        dump.redirectError(ProcessBuilder.Redirect.INHERIT);
        dump.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        if (dump.start().waitFor() != 0 || !Files.isRegularFile(backup) || Files.size(backup) == 0) {
            throw new IllegalStateException("Backup failed; no migrations executed");
        }
        System.out.println("Backup: " + backup + " (" + Files.size(backup) + " bytes)");
        Flyway.configure().dataSource(URL, user, password).locations("classpath:db/migration")
                .outOfOrder(true).target("10").load().migrate();
        Flyway.configure().dataSource(URL, user, password).locations("classpath:db/migration").target("11").load().validate();
        System.out.println("V10 recovered; strict validation through V11 passed. Normal startup can apply V12/V13. No permanent out-of-order setting was added.");
    }
}
