package com.skillcraft.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Optionally ensures the target SQL Server database exists before HikariCP and Flyway start.
 * Disabled by default; enable in fresh container deployments via SKILLCRAFT_DB_AUTO_CREATE=true.
 */
public class SqlServerDatabaseInitializer implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    private static final Logger log = LoggerFactory.getLogger(SqlServerDatabaseInitializer.class);
    private static final Pattern DATABASE_NAME_PATTERN =
            Pattern.compile("(?i)(databaseName|database)=([^;]+)");
    private static final Pattern SAFE_IDENTIFIER_PATTERN =
            Pattern.compile("^[A-Za-z0-9_]+$");
    private static final int MAX_ATTEMPTS = 20;
    private static final long RETRY_DELAY_MS = 3000L;

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment env = event.getEnvironment();
        boolean enabled = Boolean.parseBoolean(env.getProperty("SKILLCRAFT_DB_AUTO_CREATE", "false"));
        if (!enabled) {
            return;
        }

        String jdbcUrl = env.getProperty("spring.datasource.url");
        String username = env.getProperty("spring.datasource.username");
        String password = env.getProperty("spring.datasource.password");
        if (jdbcUrl == null || jdbcUrl.isBlank() || !jdbcUrl.startsWith("jdbc:sqlserver:")) {
            return;
        }

        Matcher matcher = DATABASE_NAME_PATTERN.matcher(jdbcUrl);
        if (!matcher.find()) {
            return;
        }

        String dbName = matcher.group(2).trim();
        if (!SAFE_IDENTIFIER_PATTERN.matcher(dbName).matches() || "master".equalsIgnoreCase(dbName)) {
            return;
        }

        String masterUrl = matcher.replaceFirst("$1=master");

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try (Connection conn = DriverManager.getConnection(masterUrl, username, password);
                 Statement stmt = conn.createStatement()) {
                stmt.execute("IF DB_ID(N'" + dbName + "') IS NULL CREATE DATABASE [" + dbName + "]");
                log.info("Verified SQL Server database '{}' exists.", dbName);
                return;
            } catch (Exception ex) {
                log.warn("Waiting for SQL Server to be ready (attempt {}/{}): {}", attempt, MAX_ATTEMPTS, ex.getMessage());
                if (attempt == MAX_ATTEMPTS) {
                    throw new IllegalStateException("Failed to initialize SQL Server database '" + dbName + "'", ex);
                }
                try {
                    Thread.sleep(RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while waiting for SQL Server", ie);
                }
            }
        }
    }
}
