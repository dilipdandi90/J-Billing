package com.jbilling.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Production DataSource from a DATABASE_URL like {@code postgresql://user:pass@host:5432/db}
 * (the format Render, Railway, Heroku etc. give you). A ready JDBC URL ({@code jdbc:...})
 * is also accepted.
 */
@Configuration
@Profile("prod")
public class DatabaseUrlConfig {

    @Bean
    public DataSource dataSource(@Value("${DATABASE_URL}") String databaseUrl,
                                 @Value("${spring.datasource.hikari.maximum-pool-size:5}") int maxPool) {
        HikariDataSource ds = new HikariDataSource();
        ds.setMaximumPoolSize(maxPool);
        ds.setMinimumIdle(1);

        if (databaseUrl.startsWith("jdbc:")) {
            ds.setJdbcUrl(databaseUrl);
            return ds;
        }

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
