package com.dinomuseum.analytics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class EventRepository {

    private static final String INSERT = """
            INSERT OR IGNORE INTO events (id, install_id, name, ts, received_at, version, platform, props)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbc;

    public EventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Пишет пачку одной транзакцией. Дубли (тот же id — игра повторила отправку)
     * молча пропускаются. Возвращает число реально добавленных событий.
     */
    @Transactional
    public int insertAll(List<ValidEvent> events) {
        if (events.isEmpty()) {
            return 0;
        }
        int[][] results = jdbc.batchUpdate(INSERT, events, events.size(), (ps, e) -> {
            ps.setString(1, e.id());
            ps.setString(2, e.installId());
            ps.setString(3, e.name());
            ps.setLong(4, e.ts());
            ps.setLong(5, e.receivedAt());
            ps.setString(6, e.version());
            ps.setString(7, e.platform());
            ps.setString(8, e.propsJson());
        });
        int inserted = 0;
        for (int[] chunk : results) {
            for (int count : chunk) {
                // SUCCESS_NO_INFO (-2) считаем вставкой: драйвер не сказал, был ли дубль
                if (count > 0 || count == java.sql.Statement.SUCCESS_NO_INFO) {
                    inserted++;
                }
            }
        }
        return inserted;
    }
}
