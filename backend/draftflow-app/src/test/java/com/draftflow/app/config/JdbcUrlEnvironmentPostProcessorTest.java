package com.draftflow.app.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcUrlEnvironmentPostProcessorTest {

    private final JdbcUrlEnvironmentPostProcessor processor = new JdbcUrlEnvironmentPostProcessor();

    @Test
    void normalizesSupabasePostgresUriIntoJdbcUrlAndCredentials() {
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "spring.datasource.url", "postgresql://postgres.abcxyz:secret%40123@aws-0-ap-south-1.pooler.supabase.com:5432/postgres"
        )));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://aws-0-ap-south-1.pooler.supabase.com:5432/postgres?sslmode=require&prepareThreshold=0");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("postgres.abcxyz");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("secret@123");
    }

    @Test
    void normalizesJdbcPrefixedUrlWithEmbeddedCredentials() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("spring.datasource.url", "jdbc:postgresql://postgres.abc:pass123@aws-0-us-east-1.pooler.supabase.com:5432/postgres");

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres?sslmode=require&prepareThreshold=0");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("postgres.abc");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("pass123");
    }

    @Test
    void leavesStandardJdbcUrlUntouched() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/draftflow");

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://localhost:5432/draftflow");
    }
}
