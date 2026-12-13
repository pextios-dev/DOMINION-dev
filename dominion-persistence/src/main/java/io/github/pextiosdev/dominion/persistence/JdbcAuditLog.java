package io.github.pextiosdev.dominion.persistence;

import io.github.pextiosdev.dominion.core.audit.AuditLog;
import javax.sql.DataSource;

public final class JdbcAuditLog implements AuditLog {
    private final DataSource dataSource;

    public JdbcAuditLog(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void record(String actor, String action, String details) {
        Sql.transaction(dataSource, "audit", connection -> Sql.update(connection,
                "insert into audit_log (actor, action, details) values (?, ?, ?)", actor, action, details));
    }
}
