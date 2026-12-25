package com.dinomuseum.analytics;

/** Событие после проверки — в таком виде оно пишется в базу. */
public record ValidEvent(
        String id,
        String installId,
        String name,
        long ts,
        long receivedAt,
        String version,
        String platform,
        String propsJson
) {
}
