package dev.stablecoin.agent.ingester.api.event;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

/**
 * The Kafka header names every ingester event record carries (system design §3.1). Each record also carries Spring
 * Kafka's JSON type header, {@code __TypeId__}, holding the event's fully-qualified class name in this package.
 */
@NoArgsConstructor(access = PRIVATE)
public final class EventHeaders {

    /**
     * A fresh UUID per publish, for skipping duplicates. Its value is the UUID's standard text form
     * ({@code UUID.toString()}) encoded as UTF-8.
     */
    public static final String EVENT_ID = "X-Event-Id";
}
