package com.dinomuseum.analytics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * SQL для страницы /stats. «День» везде — местная дата по analytics.utc-offset-minutes.
 * Активным в день считается игрок, у которого в этот день есть любое событие.
 */
@Component
public class StatsRepository {

    private final JdbcTemplate jdbc;
    /** Например '+180 minutes'. Число из конфигурации, проверено в AnalyticsProperties. */
    private final String offset;

    public StatsRepository(JdbcTemplate jdbc, AnalyticsProperties props) {
        this.jdbc = jdbc;
        this.offset = "'" + props.sqliteOffsetModifier() + "'";
    }

    private String day(String tsColumn) {
        return "date(" + tsColumn + ", 'unixepoch', " + offset + ")";
    }

    /** Сегодняшняя местная дата по часам сервера, YYYY-MM-DD. */
    public String today() {
        return jdbc.queryForObject("SELECT date('now', " + offset + ")", String.class);
    }

    public Map<String, Object> overview(String today) {
        return jdbc.queryForMap("""
                WITH first AS (SELECT install_id, MIN(%1$s) AS d0 FROM events GROUP BY install_id)
                SELECT
                  (SELECT COUNT(*) FROM first)                                         AS players,
                  (SELECT COUNT(*) FROM first WHERE d0 = ?)                            AS new_today,
                  (SELECT COUNT(*) FROM first WHERE d0 >= date(?, '-6 days'))          AS new_7d,
                  (SELECT COUNT(DISTINCT install_id) FROM events WHERE %1$s = ?)       AS active_today,
                  (SELECT COUNT(DISTINCT install_id) FROM events
                     WHERE %1$s >= date(?, '-6 days'))                                 AS active_7d,
                  (SELECT COUNT(*) FROM events)                                        AS events_total,
                  (SELECT MAX(received_at) FROM events)                                AS last_received
                """.formatted(day("ts")), today, today, today, today);
    }

    /** По дням: новые игроки, активные, сессии, средняя сессия, завершения обучения. */
    public List<Map<String, Object>> daily(String today, int days) {
        return jdbc.queryForList("""
                WITH ev AS (SELECT install_id, name, props, %1$s AS day FROM events),
                     first AS (SELECT install_id, MIN(day) AS d0 FROM ev GROUP BY install_id)
                SELECT e.day                                                         AS day,
                       (SELECT COUNT(*) FROM first f WHERE f.d0 = e.day)              AS new_players,
                       COUNT(DISTINCT e.install_id)                                   AS active,
                       SUM(e.name = 'session_start')                                  AS sessions,
                       AVG(CASE WHEN e.name = 'session_end'
                                THEN json_extract(e.props, '$.duration_sec') END)     AS avg_session_sec,
                       SUM(e.name = 'tutorial_done')                                  AS tutorials
                FROM ev e
                WHERE e.day > date(?, ?)
                GROUP BY e.day
                ORDER BY e.day DESC
                """.formatted(day("ts")), today, "-" + days + " days");
    }

    /** Обучение: сколько игроков вообще, сколько прошли, среднее время от первого запуска. */
    public Map<String, Object> tutorial() {
        return jdbc.queryForMap("""
                WITH first AS (SELECT install_id, MIN(ts) AS t0 FROM events GROUP BY install_id),
                     done  AS (SELECT install_id, MIN(ts) AS t1 FROM events
                               WHERE name = 'tutorial_done' GROUP BY install_id)
                SELECT COUNT(*)                   AS players,
                       COUNT(done.install_id)     AS finished,
                       AVG(done.t1 - first.t0)    AS avg_sec_to_finish
                FROM first LEFT JOIN done ON done.install_id = first.install_id
                """);
    }

    /**
     * Удержание по когортам (день первого события). dN — сколько из когорты
     * были активны ровно на N-й день после первого.
     */
    public List<Map<String, Object>> retention(String today, int days) {
        return jdbc.queryForList("""
                WITH act AS (SELECT DISTINCT install_id, %1$s AS day FROM events),
                     first AS (SELECT install_id, MIN(day) AS d0 FROM act GROUP BY install_id)
                SELECT f.d0      AS cohort,
                       COUNT(*)  AS players,
                       SUM(EXISTS(SELECT 1 FROM act a WHERE a.install_id = f.install_id
                                  AND a.day = date(f.d0, '+1 day')))  AS d1,
                       SUM(EXISTS(SELECT 1 FROM act a WHERE a.install_id = f.install_id
                                  AND a.day = date(f.d0, '+3 day')))  AS d3,
                       SUM(EXISTS(SELECT 1 FROM act a WHERE a.install_id = f.install_id
                                  AND a.day = date(f.d0, '+7 day')))  AS d7,
                       SUM(EXISTS(SELECT 1 FROM act a WHERE a.install_id = f.install_id
                                  AND a.day = date(f.d0, '+14 day'))) AS d14,
                       SUM(EXISTS(SELECT 1 FROM act a WHERE a.install_id = f.install_id
                                  AND a.day = date(f.d0, '+30 day'))) AS d30
                FROM first f
                WHERE f.d0 > date(?, ?)
                GROUP BY f.d0
                ORDER BY f.d0 DESC
                """.formatted(day("ts")), today, "-" + days + " days");
    }

    /** Достижения: сколько игроков получили и за сколько времени от первого запуска. */
    public List<Map<String, Object>> achievements() {
        return jdbc.queryForList("""
                WITH first AS (SELECT install_id, MIN(ts) AS t0 FROM events GROUP BY install_id),
                     a AS (SELECT install_id, json_extract(props, '$.id') AS achievement, MIN(ts) AS t
                           FROM events WHERE name = 'achievement'
                           GROUP BY install_id, achievement)
                SELECT a.achievement           AS achievement,
                       COUNT(*)                AS players,
                       AVG(a.t - first.t0)     AS avg_sec_to_get
                FROM a JOIN first ON first.install_id = a.install_id
                GROUP BY a.achievement
                ORDER BY players DESC
                """);
    }

    /** Версии и платформы за последние 7 дней (по времени получения). */
    public List<Map<String, Object>> versions(long sinceReceivedAt) {
        return jdbc.queryForList("""
                SELECT COALESCE(version, '?')       AS version,
                       COALESCE(platform, '?')      AS platform,
                       COUNT(DISTINCT install_id)   AS players,
                       MAX(received_at)             AS last_received
                FROM events
                WHERE received_at >= ?
                GROUP BY version, platform
                ORDER BY last_received DESC
                """, sinceReceivedAt);
    }
}
