package com.flywaysafetychecker.service;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.SQLException;

@Service
public class DatabaseContainerService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseContainerService.class);

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final String DB_NAME = "safetycheck";
    private static final String APP_USER = "appuser";
    private static final String APP_PASSWORD = "apppassword";
    private static final String SUPERUSER = "postgres";
    private static final String SUPERUSER_PASSWORD = "postgres";

    private PostgreSQLContainer<?> container;
    private HikariDataSource appDataSource;
    private HikariDataSource superuserDataSource;

    public void start() {
        log.info("Starting PostgreSQL container...");
        container = new PostgreSQLContainer<>(POSTGRES_IMAGE)
                .withDatabaseName(DB_NAME)
                .withUsername(SUPERUSER)
                .withPassword(SUPERUSER_PASSWORD)
                .withInitScript("init/grant-superuser.sql");

        container.start();
        log.info("PostgreSQL container started at: {}", container.getJdbcUrl());

        String jdbcUrl = container.getJdbcUrl();

        appDataSource = buildDataSource(jdbcUrl, APP_USER, APP_PASSWORD, "app-pool", 5);
        superuserDataSource = buildDataSource(jdbcUrl, SUPERUSER, SUPERUSER_PASSWORD, "superuser-pool", 2);
    }

    private HikariDataSource buildDataSource(String jdbcUrl, String username, String password,
                                              String poolName, int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setPoolName(poolName);
        config.setMaximumPoolSize(poolSize);
        config.setDriverClassName("org.postgresql.Driver");
        return new HikariDataSource(config);
    }

    public Connection getConnection() throws SQLException {
        return appDataSource.getConnection();
    }

    public Connection getSuperuserConnection() throws SQLException {
        return superuserDataSource.getConnection();
    }

    public String getJdbcUrl() {
        return container.getJdbcUrl();
    }

    public String getAppUser() {
        return APP_USER;
    }

    public String getAppPassword() {
        return APP_PASSWORD;
    }

    @PreDestroy
    public void stop() {
        log.info("Stopping PostgreSQL container...");
        if (appDataSource != null) {
            appDataSource.close();
        }
        if (superuserDataSource != null) {
            superuserDataSource.close();
        }
        if (container != null && container.isRunning()) {
            container.stop();
        }
    }
}
