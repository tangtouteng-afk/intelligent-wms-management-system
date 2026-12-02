package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import java.sql.Connection;
import java.sql.Statement;

/** Merge NULL/empty batch balances before enforcing the existing unique key. */
public class V9__normalize_inventory_batches extends BaseJavaMigration {
    @Override
    public boolean canExecuteInTransaction() { return false; }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try (Statement sql = connection.createStatement()) {
            // Temporary table DDL does not implicitly commit in MySQL.
            sql.execute("CREATE TEMPORARY TABLE wms_inventory_merge AS SELECT MIN(inventory_id) keeper, "
                    + "material_id, location_id, COALESCE(batch_no,'') batch_key, SUM(quantity) qty, "
                    + "SUM(locked_quantity) locked, MAX(last_inbound_time) last_in, MAX(last_outbound_time) last_out "
                    + "FROM inventory GROUP BY material_id,location_id,COALESCE(batch_no,'')");
            sql.executeUpdate("UPDATE inventory i JOIN wms_inventory_merge m ON i.inventory_id=m.keeper "
                    + "SET i.quantity=m.qty,i.locked_quantity=m.locked,i.last_inbound_time=m.last_in,i.last_outbound_time=m.last_out");
            sql.executeUpdate("DELETE i FROM inventory i JOIN wms_inventory_merge m ON i.material_id=m.material_id "
                    + "AND i.location_id=m.location_id AND COALESCE(i.batch_no,'')=m.batch_key WHERE i.inventory_id != m.keeper");
            sql.executeUpdate("UPDATE inventory SET batch_no='' WHERE batch_no IS NULL");
            connection.commit();
            sql.execute("DROP TEMPORARY TABLE wms_inventory_merge");
            sql.execute("ALTER TABLE inventory MODIFY batch_no VARCHAR(30) NOT NULL DEFAULT '' COMMENT '批次号，空字符串表示无批次'");
        } catch (Exception failure) {
            connection.rollback();
            throw failure;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }
}
