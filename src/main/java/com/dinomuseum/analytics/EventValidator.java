package com.dinomuseum.analytics;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Проверяет одно входящее событие. Без Spring — чтобы легко тестировать.
 * Возвращает null, если событие нужно отбросить.
 */
final class EventValidator {

    private static final Pattern PROP_KEY = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern SHORT_TEXT = Pattern.compile("[A-Za-z0-9 ._()+\\-]{1,32}");
    private static final int MAX_PROPS = 10;
    private static final int MAX_PROP_STRING = 100;
    private static final long MAX_SESSION_SEC = 7L * 24 * 3600;
    private static final long FUTURE_TOLERANCE_SEC = 24 * 3600;

    private final Set<String> allowedEvents;
    private final Set<String> allowedAchievements;
    private final long maxAgeSec;

    EventValidator(Iterable<String> allowedEvents, Iterable<String> allowedAchievements, int maxEventAgeDays) {
        this.allowedEvents = toSet(allowedEvents);
        this.allowedAchievements = toSet(allowedAchievements);
        this.maxAgeSec = maxEventAgeDays * 24L * 3600;
    }

    ValidEvent validate(IncomingBatch.IncomingEvent e, long nowSec) {
        if (e == null) {
            return null;
        }
        if (!isUuid(e.id()) || !isUuid(e.installId())) {
            return null;
        }
        if (e.name() == null || !allowedEvents.contains(e.name())) {
            return null;
        }

        Map<String, Object> props = e.props();
        if (props != null) {
            if (props.size() > MAX_PROPS) {
                return null;
            }
            for (Map.Entry<String, Object> p : props.entrySet()) {
                if (!PROP_KEY.matcher(p.getKey()).matches() || !isAllowedValue(p.getValue())) {
                    return null;
                }
            }
        }

        // Правила для конкретных событий
        switch (e.name()) {
            case "session_end" -> {
                Object d = props == null ? null : props.get("duration_sec");
                if (!(d instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > MAX_SESSION_SEC) {
                    return null;
                }
            }
            case "achievement" -> {
                Object id = props == null ? null : props.get("id");
                if (!(id instanceof String s) || !allowedAchievements.contains(s)) {
                    return null;
                }
            }
            default -> {
            }
        }

        // Время с телефона: если часы явно врут, берём время получения
        long ts = e.ts() == null ? nowSec : e.ts();
        if (ts > nowSec + FUTURE_TOLERANCE_SEC || ts < nowSec - maxAgeSec) {
            ts = nowSec;
        }

        return new ValidEvent(
                e.id().toLowerCase(),
                e.installId().toLowerCase(),
                e.name(),
                ts,
                nowSec,
                shortText(e.version()),
                shortText(e.platform()),
                PropsJson.write(props));
    }

    private static boolean isAllowedValue(Object v) {
        if (v instanceof String s) {
            return s.length() <= MAX_PROP_STRING;
        }
        if (v instanceof Number n) {
            return Double.isFinite(n.doubleValue());
        }
        return v instanceof Boolean;
    }

    private static String shortText(String s) {
        return s != null && SHORT_TEXT.matcher(s).matches() ? s : null;
    }

    private static boolean isUuid(String s) {
        if (s == null || s.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(s);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static Set<String> toSet(Iterable<String> items) {
        java.util.HashSet<String> set = new java.util.HashSet<>();
        if (items != null) {
            items.forEach(set::add);
        }
        return Set.copyOf(set);
    }
}
