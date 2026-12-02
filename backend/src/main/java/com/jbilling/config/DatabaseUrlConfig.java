package com.jbilling.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.io.File;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Production DataSource.
 * <ul>
 *   <li>No DATABASE_URL set → file database (H2) stored in the folder {@code DB_DIR}
 *       (default {@code ./database}, i.e. /app/database inside Docker).</li>
 *   <li>DATABASE_URL = {@code postgresql://user:pass@host:5432/db} → PostgreSQL
 *       (format given by Render, Neon, Railway…). A ready {@code jdbc:...} URL also works.</li>
 * </ul>
 */
@Configuration
@Profile("prod")
public class DatabaseUrlConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseUrlConfig.class);

    @Bean
    public DataSource dataSource(@Value("${DATABASE_URL:}") String databaseUrl,
                                 @Value("${DB_DIR:./database}") String dbDir,
                                 @Value("${spring.datasource.hikari.maximum-pool-size:5}") int maxPool) {
        HikariDataSource ds = new HikariDataSource();
        ds.setMaximumPoolSize(maxPool);
        ds.setMinimumIdle(1);
        databaseUrl = databaseUrl.trim();

        // ---- File database in a folder ----
        if (databaseUrl.isEmpty()) {
            File dir = new File(dbDir).getAbsoluteFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("Cannot create database folder " + dir);
            }
            String path = dir.getPath().replace('\\', '/');
            log.warn("Using file database in folder {} (set DATABASE_URL to use PostgreSQL). "
                    + "On hosts without a persistent disk this folder is reset on every restart.", path);
            ds.setJdbcUrl("jdbc:h2:file:" + path + "/jbilling");
            ds.setDriverClassName("org.h2.Driver");
            ds.setUsername("sa");
            ds.setPassword("");
            return ds;
        }

        // ---- Ready JDBC URL ----
        if (databaseUrl.startsWith("jdbc:")) {
            ds.setJdbcUrl(databaseUrl);
            return ds;
        }

        // ---- postgresql://user:pass@host:port/db?params ----
        URI uri = URI.create(databaseUrl.replaceFirst("^postgres(ql)?://", "postgresql://"));
        String host = uri.getHost();
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String db = uri.getPath().replaceFirst("^/", "");
        String query = uri.getQuery() == null ? "" : "?" + uri.getQuery();

        ds.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + "/" + db + query);
        ds.setDriverClassName("org.postgresql.Driver");
        if (uri.getUserInfo() != null) {
            String[] parts = uri.getUserInfo().split(":", 2);
            ds.setUsername(URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
            if (parts.length > 1) ds.setPassword(URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
        }
        return ds;
    }
}
