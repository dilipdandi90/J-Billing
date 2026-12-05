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
 * Production DataSource. Pick ONE of these (environment variables on Render / any host):
 * <ol>
 *   <li><b>MySQL, separate values</b>: DB_HOST, DB_PORT (default 3306), DB_NAME, DB_USERNAME, DB_PASSWORD
 *       and optional DB_PARAMS (extra JDBC options, e.g. {@code sslMode=REQUIRED}).</li>
 *   <li><b>One URL</b> in DATABASE_URL:
 *       {@code mysql://user:pass@host:3306/db}, {@code postgresql://user:pass@host:5432/db}
 *       or a ready {@code jdbc:...} URL (then DB_USERNAME / DB_PASSWORD are used if given).</li>
 *   <li><b>Nothing set</b>: file database (H2) in the folder DB_DIR (default ./database).</li>
 * </ol>
 * Tables are created / updated automatically on start.
 */
@Configuration
@Profile("prod")
public class DatabaseUrlConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseUrlConfig.class);
    /** Sensible defaults for MySQL / MariaDB (Indian time zone, works with MySQL 8 default auth). */
    private static final String MYSQL_DEFAULTS = "serverTimezone=Asia/Kolkata&allowPublicKeyRetrieval=true&characterEncoding=UTF-8";

    @Bean
    public DataSource dataSource(@Value("${DATABASE_URL:}") String databaseUrl,
                                 @Value("${DB_HOST:}") String dbHost,
                                 @Value("${DB_PORT:3306}") String dbPort,
                                 @Value("${DB_NAME:jbilling}") String dbName,
                                 @Value("${DB_USERNAME:${DB_USER:}}") String dbUser,
                                 @Value("${DB_PASSWORD:}") String dbPassword,
                                 @Value("${DB_PARAMS:}") String dbParams,
                                 @Value("${DB_DIR:./database}") String dbDir,
                                 @Value("${spring.datasource.hikari.maximum-pool-size:5}") int maxPool) {
        HikariDataSource ds = new HikariDataSource();
        ds.setMaximumPoolSize(maxPool);
        ds.setMinimumIdle(1);
        ds.setConnectionTimeout(30_000);
        databaseUrl = databaseUrl.trim();
        dbHost = dbHost.trim();

        // ---- 1. MySQL from separate values ----
        if (!dbHost.isEmpty()) {
            String url = "jdbc:mysql://" + dbHost + ":" + dbPort.trim() + "/" + dbName.trim() + "?" + mysqlParams(dbParams.trim());
            mysql(ds, url, dbUser.trim(), dbPassword);
            log.info("Using MySQL database {} on {}:{}", dbName, dbHost, dbPort);
            return ds;
        }

        // ---- 3. File database in a folder ----
        if (databaseUrl.isEmpty()) {
            File dir = new File(dbDir).getAbsoluteFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IllegalStateException("Cannot create database folder " + dir);
            }
            String path = dir.getPath().replace('\\', '/');
            log.warn("Using file database in folder {} (set DB_HOST or DATABASE_URL to use MySQL). "
                    + "On hosts without a persistent disk this folder is reset on every restart.", path);
            ds.setJdbcUrl("jdbc:h2:file:" + path + "/jbilling");
            ds.setDriverClassName("org.h2.Driver");
            ds.setUsername("sa");
            ds.setPassword("");
            return ds;
        }

        // ---- 2a. Ready JDBC URL ----
        if (databaseUrl.startsWith("jdbc:")) {
            ds.setJdbcUrl(databaseUrl);
            if (!dbUser.isBlank()) ds.setUsername(dbUser.trim());
            if (!dbPassword.isEmpty()) ds.setPassword(dbPassword);
            log.info("Using JDBC database {}", databaseUrl.replaceAll("password=[^&]*", "password=***"));
            return ds;
        }

        // ---- 2b. mysql://… or postgresql://… ----
        boolean isMysql = databaseUrl.startsWith("mysql://") || databaseUrl.startsWith("mariadb://");
        URI uri = URI.create(databaseUrl.replaceFirst("^(postgres|postgresql|mysql|mariadb)://", "x://"));
        String host = uri.getHost();
        if (host == null) throw new IllegalStateException("DATABASE_URL is not valid. Example: mysql://user:password@host:3306/dbname");
        String db = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
        String user = null, pass = null;
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            user = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            if (parts.length > 1) pass = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
        }
        if (isMysql) {
            int port = uri.getPort() == -1 ? 3306 : uri.getPort();
            String extra = uri.getRawQuery() == null ? dbParams.trim() : uri.getRawQuery();
            mysql(ds, "jdbc:mysql://" + host + ":" + port + "/" + db + "?" + mysqlParams(extra), user, pass);
            log.info("Using MySQL database {} on {}:{}", db, host, port);
        } else {
            int port = uri.getPort() == -1 ? 5432 : uri.getPort();
            String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
            ds.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + "/" + db + query);
            ds.setDriverClassName("org.postgresql.Driver");
            if (user != null) ds.setUsername(user);
            if (pass != null) ds.setPassword(pass);
            log.info("Using PostgreSQL database {} on {}:{}", db, host, port);
        }
        return ds;
    }

    private static void mysql(HikariDataSource ds, String url, String user, String pass) {
        ds.setJdbcUrl(url);
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        if (user != null && !user.isEmpty()) ds.setUsername(user);
        if (pass != null) ds.setPassword(pass);
    }

    /** Owner's own options first; our defaults only for options they did not set. */
    private static String mysqlParams(String own) {
        StringBuilder sb = new StringBuilder(own == null ? "" : own.replaceFirst("^\\?", ""));
        for (String kv : MYSQL_DEFAULTS.split("&")) {
            String key = kv.substring(0, kv.indexOf('='));
            if (!sb.toString().toLowerCase().contains(key.toLowerCase() + "=")) {
                if (!sb.isEmpty()) sb.append('&');
                sb.append(kv);
            }
        }
        return sb.toString();
    }
}
