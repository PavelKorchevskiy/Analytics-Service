package com.dinomuseum.analytics;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Страница отчёта: обычный HTML, без графиков и скриптов. */
@RestController
public class StatsController {

    private static final int[] RETENTION_DAYS = {1, 3, 7, 14, 30};

    private final StatsRepository stats;
    private final ZoneOffset zone;

    public StatsController(StatsRepository stats, AnalyticsProperties props) {
        this.stats = stats;
        this.zone = ZoneOffset.ofTotalSeconds(props.utcOffsetMinutes() * 60);
    }

    @GetMapping(path = "/stats", produces = "text/html;charset=UTF-8")
    public String page(@RequestParam(defaultValue = "30") int days) {
        days = Math.max(1, Math.min(days, 365));
        String today = stats.today();
        LocalDate todayDate = LocalDate.parse(today);

        StringBuilder h = new StringBuilder(16_384);
        h.append("""
                <!DOCTYPE html>
                <html lang="ru"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Dino Museum — аналитика</title>
                <style>
                  body { font: 14px/1.4 system-ui, sans-serif; margin: 24px; color: #222; background: #fafafa; }
                  h1 { font-size: 20px; } h2 { font-size: 16px; margin-top: 32px; }
                  table { border-collapse: collapse; background: #fff; }
                  th, td { border: 1px solid #ddd; padding: 4px 10px; text-align: right; white-space: nowrap; }
                  th { background: #f0f0f0; } td:first-child, th:first-child { text-align: left; }
                  .muted { color: #888; } .cards { display: flex; flex-wrap: wrap; gap: 12px; }
                  .card { background: #fff; border: 1px solid #ddd; padding: 10px 14px; min-width: 130px; }
                  .card b { display: block; font-size: 20px; }
                </style></head><body>
                """);
        h.append("<h1>Dino Museum — аналитика</h1>");
        h.append("<p class=\"muted\">Сегодня: ").append(Html.esc(today))
                .append(" (UTC").append(Html.esc(zone.getId().equals("Z") ? "" : zone.getId())).append(")")
                .append(" · период: ").append(days).append(" дн. · ")
                .append("<a href=\"?days=7\">7</a> · <a href=\"?days=30\">30</a> · <a href=\"?days=90\">90</a></p>");

        Map<String, Object> tutorial = stats.tutorial();
        appendOverview(h, stats.overview(today));
        appendTutorial(h, tutorial);
        appendDaily(h, stats.daily(today, days));
        appendRetention(h, stats.retention(today, days), todayDate);
        appendAchievements(h, stats.achievements(), Html.num(tutorial.get("players")));
        long weekAgo = Instant.now().getEpochSecond() - 7L * 24 * 3600;
        appendVersions(h, stats.versions(weekAgo));

        h.append("</body></html>");
        return h.toString();
    }

    private void appendOverview(StringBuilder h, Map<String, Object> o) {
        h.append("<div class=\"cards\">");
        card(h, "Всего игроков", Html.num(o.get("players")));
        card(h, "Новых сегодня", Html.num(o.get("new_today")));
        card(h, "Новых за 7 дней", Html.num(o.get("new_7d")));
        card(h, "Активных сегодня", Html.num(o.get("active_today")));
        card(h, "Активных за 7 дней", Html.num(o.get("active_7d")));
        card(h, "Событий в базе", Html.num(o.get("events_total")));
        h.append("</div>");
        Object last = o.get("last_received");
        h.append("<p class=\"muted\">Последнее событие получено: ")
                .append(last == null ? "ещё не было" : formatTime(Html.num(last)))
                .append("</p>");
    }

    private void appendTutorial(StringBuilder h, Map<String, Object> t) {
        long players = Html.num(t.get("players"));
        long finished = Html.num(t.get("finished"));
        h.append("<h2>Обучение</h2><table><tr><th>Игроков</th><th>Прошли обучение</th>")
                .append("<th>Среднее время от первого запуска</th></tr><tr>")
                .append("<td>").append(players).append("</td>")
                .append("<td>").append(Html.countWithPct(finished, players)).append("</td>")
                .append("<td>").append(Html.duration(t.get("avg_sec_to_finish"))).append("</td>")
                .append("</tr></table>")
                .append("<p class=\"muted\">Время — по часам, а не по игровому времени: включает перерывы между сессиями.</p>");
    }

    private void appendDaily(StringBuilder h, List<Map<String, Object>> rows) {
        h.append("<h2>По дням</h2>");
        if (rows.isEmpty()) {
            h.append("<p class=\"muted\">Нет данных за период.</p>");
            return;
        }
        h.append("<table><tr><th>День</th><th>Новые</th><th>Активные</th><th>Сессии</th>")
                .append("<th>Средняя сессия</th><th>Прошли обучение</th></tr>");
        for (Map<String, Object> r : rows) {
            h.append("<tr><td>").append(Html.esc(r.get("day"))).append("</td>")
                    .append("<td>").append(Html.num(r.get("new_players"))).append("</td>")
                    .append("<td>").append(Html.num(r.get("active"))).append("</td>")
                    .append("<td>").append(Html.num(r.get("sessions"))).append("</td>")
                    .append("<td>").append(Html.duration(r.get("avg_session_sec"))).append("</td>")
                    .append("<td>").append(Html.num(r.get("tutorials"))).append("</td></tr>");
        }
        h.append("</table>");
    }

    private void appendRetention(StringBuilder h, List<Map<String, Object>> rows, LocalDate today) {
        h.append("<h2>Удержание по дню первого запуска</h2>");
        if (rows.isEmpty()) {
            h.append("<p class=\"muted\">Нет данных за период.</p>");
            return;
        }
        h.append("<table><tr><th>Когорта</th><th>Игроков</th>");
        for (int d : RETENTION_DAYS) {
            h.append("<th>D").append(d).append("</th>");
        }
        h.append("</tr>");

        long[] sumPlayers = new long[RETENTION_DAYS.length];
        long[] sumReturned = new long[RETENTION_DAYS.length];

        for (Map<String, Object> r : rows) {
            LocalDate cohort = LocalDate.parse(r.get("cohort").toString());
            long players = Html.num(r.get("players"));
            h.append("<tr><td>").append(cohort).append("</td><td>").append(players).append("</td>");
            for (int i = 0; i < RETENTION_DAYS.length; i++) {
                int d = RETENTION_DAYS[i];
                if (cohort.plusDays(d).isAfter(today)) {
                    h.append("<td class=\"muted\">—</td>"); // этот день для когорты ещё не наступил
                    continue;
                }
                long returned = Html.num(r.get("d" + d));
                sumPlayers[i] += players;
                sumReturned[i] += returned;
                h.append("<td>").append(Html.pct(returned, players)).append("</td>");
            }
            h.append("</tr>");
        }

        // Итог взвешен по размеру когорт; учитываются только когорты, для которых день уже наступил
        h.append("<tr><th>Итого</th><th></th>");
        for (int i = 0; i < RETENTION_DAYS.length; i++) {
            h.append("<th>").append(Html.pct(sumReturned[i], sumPlayers[i])).append("</th>");
        }
        h.append("</tr></table>")
                .append("<p class=\"muted\">DN — доля игроков когорты, заходивших ровно на N-й день после первого запуска.</p>");
    }

    private void appendAchievements(StringBuilder h, List<Map<String, Object>> rows, long totalPlayers) {
        h.append("<h2>Достижения</h2>");
        if (rows.isEmpty()) {
            h.append("<p class=\"muted\">Пока никто не получил.</p>");
            return;
        }
        h.append("<table><tr><th>Достижение</th><th>Игроков</th><th>Среднее время от первого запуска</th></tr>");
        for (Map<String, Object> r : rows) {
            h.append("<tr><td>").append(Html.esc(r.get("achievement"))).append("</td>")
                    .append("<td>").append(Html.countWithPct(Html.num(r.get("players")), totalPlayers)).append("</td>")
                    .append("<td>").append(Html.duration(r.get("avg_sec_to_get"))).append("</td></tr>");
        }
        h.append("</table>");
    }

    private void appendVersions(StringBuilder h, List<Map<String, Object>> rows) {
        h.append("<h2>Версии за 7 дней</h2>");
        if (rows.isEmpty()) {
            h.append("<p class=\"muted\">Нет данных.</p>");
            return;
        }
        h.append("<table><tr><th>Версия</th><th>Платформа</th><th>Игроков</th><th>Последнее событие</th></tr>");
        for (Map<String, Object> r : rows) {
            h.append("<tr><td>").append(Html.esc(r.get("version"))).append("</td>")
                    .append("<td>").append(Html.esc(r.get("platform"))).append("</td>")
                    .append("<td>").append(Html.num(r.get("players"))).append("</td>")
                    .append("<td>").append(formatTime(Html.num(r.get("last_received")))).append("</td></tr>");
        }
        h.append("</table>");
    }

    private static void card(StringBuilder h, String title, long value) {
        h.append("<div class=\"card\"><span class=\"muted\">").append(Html.esc(title))
                .append("</span><b>").append(value).append("</b></div>");
    }

    private String formatTime(long epochSec) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(
                Instant.ofEpochSecond(epochSec).atOffset(zone));
    }
}
