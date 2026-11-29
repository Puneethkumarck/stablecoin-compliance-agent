package dev.stablecoin.agent.ingester.infrastructure.messaging;

/** An outbox record could not be sent to Kafka. Thrown so that namastack records the failure and retries. */
class EventSendException extends RuntimeException {

    EventSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
