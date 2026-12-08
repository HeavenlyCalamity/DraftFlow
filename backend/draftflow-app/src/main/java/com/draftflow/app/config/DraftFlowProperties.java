package com.draftflow.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "draftflow")
public class DraftFlowProperties {

    private WorkerConfig worker = new WorkerConfig();
    private CorsConfig cors = new CorsConfig();

    public WorkerConfig getWorker() { return worker; }
    public void setWorker(WorkerConfig worker) { this.worker = worker; }

    public CorsConfig getCors() { return cors; }
    public void setCors(CorsConfig cors) { this.cors = cors; }

    public static class WorkerConfig {
        private String secret = "dev-worker-secret";

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
    }

    public static class CorsConfig {
        private List<String> allowedOrigins = List.of("http://localhost:5173");

        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    }
}
