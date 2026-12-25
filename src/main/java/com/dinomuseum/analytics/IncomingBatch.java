package com.dinomuseum.analytics;

import java.util.List;
import java.util.Map;

/**
 * Тело POST /api/events.
 * <pre>
 * {"events": [
 *   {"id": "uuid", "installId": "uuid", "name": "session_end", "ts": 1766400000,
 *    "version": "0.3.1", "platform": "Android", "props": {"duration_sec": 420}}
 * ]}
 * </pre>
 */
public record IncomingBatch(List<IncomingEvent> events) {

    public record IncomingEvent(
            String id,
            String installId,
            String name,
            Long ts,
            String version,
            String platform,
            Map<String, Object> props
    ) {
    }
}
