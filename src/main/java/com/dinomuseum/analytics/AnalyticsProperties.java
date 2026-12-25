package com.dinomuseum.analytics;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Настройки из application.yml (раздел analytics). */
@ConfigurationProperties(prefix = "analytics")
public record AnalyticsProperties(
        List<String> allowedEvents,
        List<String> allowedAchievements,
        int maxEventsPerBatch,
        int maxBodyBytes,
        int requestsPerMinute,
        boolean trustForwardedFor,
        int utcOffsetMinutes,
        int maxEventAgeDays,
        String statsUser,
        String statsPassword
) {
    public AnalyticsProperties {
        allowedEvents = allowedEvents == null ? List.of() : List.copyOf(allowedEvents);
        allowedAchievements = allowedAchievements == null ? List.of() : List.copyOf(allowedAchievements);
        // Сдвиг подставляется в SQL как число, поэтому держим его в разумных пределах
        if (utcOffsetMinutes < -14 * 60 || utcOffsetMinutes > 14 * 60) {
            throw new IllegalArgumentException("analytics.utc-offset-minutes вне диапазона ±840");
        }
    }

    /** Модификатор для SQLite: date(ts, 'unixepoch', '+180 minutes'). */
    public String sqliteOffsetModifier() {
        return String.format("%+d minutes", utcOffsetMinutes);
    }
}
