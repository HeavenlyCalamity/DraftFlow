package com.draftflow.app.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Converts postgres:// or postgresql:// URIs (and jdbc:postgresql://user:pass@host URLs)
 * into clean jdbc:postgresql://host:port/db URLs and separate datasource credentials.
 */
public class JdbcUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String rawUrl;
        try {
            rawUrl = environment.getProperty("spring.datasource.url");
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (!StringUtils.hasText(rawUrl)) {
            return;
        }

        String trimmed = rawUrl.trim();
        if (trimmed.startsWith("jdbc:postgresql://") && !trimmed.contains("@")) {
            return;
        }

        String normalizedScheme;
        if (trimmed.startsWith("postgres://")) {
            normalizedScheme = "postgresql://" + trimmed.substring("postgres://".length());
        } else if (trimmed.startsWith("postgresql://")) {
            normalizedScheme = trimmed;
        } else if (trimmed.startsWith("jdbc:postgresql://")) {
            normalizedScheme = trimmed.substring("jdbc:".length());
        } else {
            return;
        }

        URI uri = URI.create(normalizedScheme);
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            return;
        }
        int port = uri.getPort() > 0 ? uri.getPort() : 5432;
        String path = StringUtils.hasText(uri.getPath()) ? uri.getPath() : "/postgres";
        String query = uri.getRawQuery();
        if (!StringUtils.hasText(query)) {
            query = "sslmode=require&prepareThreshold=0";
        } else if (!query.contains("prepareThreshold=")) {
            query = query + "&prepareThreshold=0";
        }

        Map<String, Object> overrides = new HashMap<>();
        overrides.put("spring.datasource.url", "jdbc:postgresql://" + host + ":" + port + path + "?" + query);

        if (StringUtils.hasText(uri.getRawUserInfo())) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            String existingUser = safeProperty(environment, "spring.datasource.username");
            String existingPass = safeProperty(environment, "spring.datasource.password");
            if (!StringUtils.hasText(existingUser) && parts.length >= 1) {
                overrides.put("spring.datasource.username", decode(parts[0]));
            }
            if (!StringUtils.hasText(existingPass) && parts.length == 2) {
                overrides.put("spring.datasource.password", decode(parts[1]));
            }
        }

        environment.getPropertySources().addFirst(new MapPropertySource("draftflowJdbcNormalizer", overrides));
    }

    private String safeProperty(ConfigurableEnvironment env, String key) {
        try {
            return env.getProperty(key);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
