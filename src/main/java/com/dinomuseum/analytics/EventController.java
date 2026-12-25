package com.dinomuseum.analytics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class EventController {

    private static final Logger log = LoggerFactory.getLogger(EventController.class);

    private final EventRepository repository;
    private final EventValidator validator;
    private final int maxEventsPerBatch;

    public EventController(EventRepository repository, AnalyticsProperties props) {
        this.repository = repository;
        this.validator = new EventValidator(props.allowedEvents(), props.allowedAchievements(), props.maxEventAgeDays());
        this.maxEventsPerBatch = props.maxEventsPerBatch();
    }

    /**
     * Приём пачки событий.
     * 200 — пачка обработана (даже если часть событий отброшена): игра удаляет её из очереди.
     * 400 — пачка испорчена или слишком большая: повторять её бессмысленно, игра тоже удаляет.
     * 413/429/5xx — игра оставляет пачку и пробует позже.
     */
    @PostMapping(path = "/api/events", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> receive(@RequestBody IncomingBatch batch) {
        if (batch == null || batch.events() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "events required"));
        }
        if (batch.events().size() > maxEventsPerBatch) {
            return ResponseEntity.badRequest().body(Map.of("error", "too many events", "max", maxEventsPerBatch));
        }

        long now = System.currentTimeMillis() / 1000;
        List<ValidEvent> valid = new ArrayList<>(batch.events().size());
        for (IncomingBatch.IncomingEvent e : batch.events()) {
            ValidEvent v = validator.validate(e, now);
            if (v != null) {
                valid.add(v);
            }
        }

        int rejected = batch.events().size() - valid.size();
        int inserted = repository.insertAll(valid);
        int duplicates = valid.size() - inserted;

        if (rejected > 0) {
            log.debug("Отброшено событий: {} из {}", rejected, batch.events().size());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accepted", inserted);
        body.put("duplicates", duplicates);
        body.put("rejected", rejected);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
