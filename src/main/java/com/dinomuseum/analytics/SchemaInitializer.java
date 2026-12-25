package com.dinomuseum.analytics;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Создаёт таблицу при старте — до того, как сервер начнёт принимать запросы.
 * Повторный запуск ничего не ломает (IF NOT EXISTS).
 */
@Component
public class SchemaInitializer implements InitializingBean {

    private final JdbcTemplate jdbc;

    public SchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterPropertiesSet() {
        // WAL: чтение отчёта не блокирует запись событий. Режим хранится в самом файле базы.
        // PRAGMA journal_mode возвращает строку, поэтому query, а не execute.
        jdbc.queryForObject("PRAGMA journal_mode = WAL", String.class);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS events (
                    id          TEXT PRIMARY KEY,
                    install_id  TEXT    NOT NULL,
                    name        TEXT    NOT NULL,
                    ts          INTEGER NOT NULL,
                    received_at INTEGER NOT NULL,
                    version     TEXT,
                    platform    TEXT,
                    props       TEXT
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_events_name_ts ON events(name, ts)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_events_install_ts ON events(install_id, ts)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS ix_events_received ON events(received_at)");
    }
}
