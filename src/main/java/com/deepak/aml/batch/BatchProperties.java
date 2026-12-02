package com.deepak.aml.batch;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aml.batch")
public record BatchProperties(
        boolean enabled,
        String cron,
        int lookbackDays,
        int riskWindowDays,
        int weightHigh,
        int weightMedium,
        int weightLow,
        Structuring structuring) {

    public record Structuring(int bandLower, int bandUpper, int minCount, int windowHours) {
    }
}
