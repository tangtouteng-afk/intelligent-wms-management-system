package db.migration;

import com.wms.config.AutoNumberAndTraceSchemaInitializer;
import com.wms.config.PickApprovalSchemaInitializer;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** These changes used to run at every startup and hide migration failures. */
public class V10__version_legacy_schema_extensions extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        new AutoNumberAndTraceSchemaInitializer().migrate(context.getConnection());
        new PickApprovalSchemaInitializer().migrate(context.getConnection());
    }
}
