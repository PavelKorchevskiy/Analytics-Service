package com.dinomuseum.analytics;

/** Минимальные помощники для HTML без шаблонизатора. */
final class Html {

    private Html() {
    }

    static String esc(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '&' -> sb.append("&amp;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    static long num(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    /** "12 (34.5%)" или "—", если делить не на что. */
    static String countWithPct(long part, long total) {
        if (total <= 0) {
            return "—";
        }
        return part + " <span class=\"muted\">(" + String.format(java.util.Locale.ROOT, "%.1f%%", 100.0 * part / total) + ")</span>";
    }

    static String pct(long part, long total) {
        if (total <= 0) {
            return "—";
        }
        return String.format(java.util.Locale.ROOT, "%.1f%%", 100.0 * part / total);
    }

    /** Длительность в секундах → "1 ч 05 мин", "12 мин", "45 с". */
    static String duration(Object seconds) {
        if (!(seconds instanceof Number n)) {
            return "—";
        }
        long s = Math.round(n.doubleValue());
        if (s < 60) {
            return s + " с";
        }
        long m = s / 60;
        if (m < 60) {
            return m + " мин";
        }
        long h = m / 60;
        if (h < 48) {
            return h + " ч " + String.format("%02d", m % 60) + " мин";
        }
        return (h / 24) + " д " + (h % 24) + " ч";
    }
}
