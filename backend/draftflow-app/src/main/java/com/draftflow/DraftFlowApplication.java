package com.draftflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.draftflow")
@EntityScan(basePackages = "com.draftflow.core.model")
@EnableJpaRepositories(basePackages = "com.draftflow.core.repository")
@ConfigurationPropertiesScan(basePackages = "com.draftflow")
public class DraftFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(DraftFlowApplication.class, args);
    }
}
