package com.investapp.util;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Application settings loaded from a config.properties file (secrets are kept out of source control). */
public final class AppConfig {
    private final Properties props;

    private AppConfig(Properties props) {
        this.props = props;
    }

    public static AppConfig load(Path path) {
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("Missing config.properties \u2013 copy config.example.properties");
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path + ": " + e.getMessage(), e);
        }
        return new AppConfig(p);
    }

    public String dbUrl() {
        return require("db.url");
    }

    public String dbUser() {
        return require("db.user");
    }

    public String dbPassword() {
        return require("db.password");
    }

    public String finnhubKey() {
        return require("finnhub.key");
    }

    private String require(String key) {
        String v = props.getProperty(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("config.properties is missing '" + key + "'");
        }
        return v.trim();
    }
}
