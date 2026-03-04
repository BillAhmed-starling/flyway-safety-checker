package com.flywaysafetychecker.service;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

@Service
public class MigrationService {

    private static final Logger log = LoggerFactory.getLogger(MigrationService.class);

    private final DatabaseContainerService containerService;

    public MigrationService(DatabaseContainerService containerService) {
        this.containerService = containerService;
    }

    public void applyMigrations() {
        log.info("Applying Flyway migrations...");
        buildFlyway().migrate();
        log.info("Migrations applied successfully.");
    }

    public void resetSchema() {
        log.info("Resetting schema...");
        try (Connection conn = containerService.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP SCHEMA public CASCADE");
            stmt.execute("CREATE SCHEMA public");
            stmt.execute("GRANT ALL ON SCHEMA public TO " + containerService.getAppUser());
            stmt.execute("GRANT ALL ON SCHEMA public TO public");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to reset schema", e);
        }
        applyMigrations();
        log.info("Schema reset complete.");
    }

    private Flyway buildFlyway() {
        return Flyway.configure()
                .dataSource(
                        containerService.getJdbcUrl(),
                        containerService.getAppUser(),
                        containerService.getAppPassword()
                )
                .locations("classpath:db/migration")
                .load();
    }
}
