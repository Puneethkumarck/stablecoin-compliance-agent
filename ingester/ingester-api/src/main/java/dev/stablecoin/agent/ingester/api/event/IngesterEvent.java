package dev.stablecoin.agent.ingester.api.event;

/**
 * Every event the ingester publishes (system design §3.2). Each one is a record in this package with a
 * {@code public static final String TOPIC}, and joins the {@code permits} list when its epic adds it.
 *
 * <p>The family is sealed so that the ingester's publisher and outbox handler resolve each event's key and topic
 * with an exhaustive {@code switch}: an event added without them fails to compile. Every permitted type must sit in
 * this package, because this module is not a named module.
 */
public sealed interface IngesterEvent permits SourceFetchFailed {}
