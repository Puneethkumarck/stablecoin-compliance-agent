package dev.stablecoin.agent.ingester.api.event;

import java.util.Map;

/**
 * One Kafka record as it travels on the wire: what a consumer receives, byte for byte.
 *
 * @param topic the topic it was sent to
 * @param key the record key
 * @param headers every header the record carries, by name, with its raw value
 * @param value the value bytes exactly as sent
 */
public record WireRecord(String topic, String key, Map<String, byte[]> headers, byte[] value) {}
