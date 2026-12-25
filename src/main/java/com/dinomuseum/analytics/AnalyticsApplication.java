package com.dinomuseum.analytics;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AnalyticsApplication {

    public static void main(String[] args) throws IOException {
        // SQLite создаёт файл базы сам, но не папку для него
        String dbPath = System.getenv().getOrDefault("ANALYTICS_DB", "./data/analytics.db");
        Path parent = Path.of(dbPath).toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        SpringApplication.run(AnalyticsApplication.class, args);
    }
}
