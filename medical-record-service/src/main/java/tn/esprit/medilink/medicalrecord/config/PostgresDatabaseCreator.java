package tn.esprit.medilink.medicalrecord.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PostgreSQL has no "createDatabaseIfNotExist" option (unlike MySQL).
 * Before the DataSource starts, this connects to the default "postgres" database and creates
 * the configured database if it is missing. Registered in META-INF/spring.factories.
 */
public class PostgresDatabaseCreator implements EnvironmentPostProcessor, Ordered {

    private static final Pattern URL = Pattern.compile("^(jdbc:postgresql://[^/]+/)([A-Za-z0-9_]+)(.*)$");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        String url = env.getProperty("spring.datasource.url");
        if (url == null || !url.startsWith("jdbc:postgresql:")) return;
        Matcher m = URL.matcher(url);
        if (!m.matches()) return;
        String dbName = m.group(2);
        String adminUrl = m.group(1) + "postgres" + m.group(3);
        String user = env.getProperty("spring.datasource.username");
        String password = env.getProperty("spring.datasource.password");
        try (Connection c = DriverManager.getConnection(adminUrl, user, password);
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            ps.setString(1, dbName);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    try (Statement st = c.createStatement()) {
                        st.executeUpdate("CREATE DATABASE \"" + dbName + "\"");
                    }
                    System.out.println("[medical-record-service] PostgreSQL database '" + dbName + "' created");
                }
            }
        } catch (Exception e) {
            // Not fatal: the normal startup will report a clear connection error if the DB is really unreachable.
            System.err.println("[medical-record-service] Could not check/create database '" + dbName + "': "
                    + e.getMessage());
        }
    }

    @Override
    public int getOrder() {
        // after application.yml / application-local.yml have been loaded
        return Ordered.LOWEST_PRECEDENCE;
    }
}
