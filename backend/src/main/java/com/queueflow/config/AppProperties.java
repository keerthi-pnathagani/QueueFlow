package com.queueflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "queueflow")
public record AppProperties(Security security, Cors cors, Seed seed, Engine engine, Mail mail) {

    public record Security(String jwtSecret, long tokenValidityMinutes) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Seed(boolean enabled) {
    }

    public record Engine(boolean workStealing, int etaLookbackDays) {
    }

    public record Mail(boolean enabled, String fromAddress, String fromName, String appUrl, int maxAttempts,
                       String dailyReportCron, int passwordResetValidityMinutes) {
    }
}
