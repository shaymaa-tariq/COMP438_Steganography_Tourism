package com.birzeit.comp438.stego.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;


public final class AppConfig {

    private final Properties properties = new Properties();

    public AppConfig() {
        try (InputStream in = AppConfig.class.getClassLoader()
                .getResourceAsStream("application.properties")) {
            if (in != null) {
                properties.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read application.properties", e);
        }
    }

    public int serverPort() {
        return intValue("server.port", 8088);
    }

    public long maxFileSizeBytes() {
        return sizeValue("spring.servlet.multipart.max-file-size", 40L * 1024 * 1024);
    }

    public long maxRequestSizeBytes() {
        return sizeValue("spring.servlet.multipart.max-request-size", 80L * 1024 * 1024);
    }

    public boolean templateCache() {
        return Boolean.parseBoolean(properties.getProperty("spring.thymeleaf.cache", "false"));
    }

    public String applicationName() {
        return properties.getProperty("spring.application.name", "SafarGuard");
    }

    private int intValue(String key, int fallback) {
        try {
            return Integer.parseInt(properties.getProperty(key, String.valueOf(fallback)).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private long sizeValue(String key, long fallback) {
        String raw = properties.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        long multiplier = 1;
        if (value.endsWith("KB")) {
            multiplier = 1024;
            value = value.substring(0, value.length() - 2);
        } else if (value.endsWith("MB")) {
            multiplier = 1024L * 1024;
            value = value.substring(0, value.length() - 2);
        } else if (value.endsWith("GB")) {
            multiplier = 1024L * 1024 * 1024;
            value = value.substring(0, value.length() - 2);
        } else if (value.endsWith("B")) {
            value = value.substring(0, value.length() - 1);
        }
        try {
            return Long.parseLong(value.trim()) * multiplier;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
