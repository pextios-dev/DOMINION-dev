package io.github.pextiosdev.dominion.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;

/** Connection pool and schema migrations. */
public final class Database implements AutoCloseable {
    private final HikariDataSource pool;

    private Database(HikariDataSource pool) {
        this.pool = pool;
    }

    /** Opens the pool and fails fast if the server cannot be reached. */
    public static Database open(String url, String user, String password, int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setDriverClassName("org.postgresql.Driver");
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(poolSize);
        config.setConnectionTimeout(5_000);
        config.setPoolName("dominion");
        return new Database(new HikariDataSource(config));
    }

    /** Applies pending migrations and returns how many were applied. */
    public int migrate() {
        ClassLoader loader = Database.class.getClassLoader();
        return Flyway.configure(loader).dataSource(pool).locations("classpath:db/migration").load()
                .migrate().migrationsExecuted;
    }

    public DataSource dataSource() {
        return pool;
    }

    public boolean isReachable() {
        try (Connection connection = pool.getConnection()) {
            return connection.isValid(2);
        } catch (SQLException unreachable) {
            return false;
        }
    }

    @Override
    public void close() {
        pool.close();
    }
}
