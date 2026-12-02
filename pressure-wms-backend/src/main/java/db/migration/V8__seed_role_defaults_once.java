package db.migration;

import com.wms.config.RbacPermissionMatrixInitializer;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V8__seed_role_defaults_once extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        new RbacPermissionMatrixInitializer().migrate(context.getConnection());
    }
}
