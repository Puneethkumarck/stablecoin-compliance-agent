-- Every event from the ingester, recorded once by its X-Event-Id (system design §3.1, ADR 0022).
-- The listener only inserts here; E2's loader claims rows and processes each Instrument's events in published
-- order, which is why the Kafka partition and offset are kept. Operational data: no tenant_id or generation_id
-- (ADR 0010). E2 adds the loader's claim, attempts and parked columns and the indexes its order needs (design D6).
CREATE TABLE event_inbox (
    event_id        uuid        PRIMARY KEY,
    topic           text        NOT NULL,
    record_key      text        NOT NULL,
    event_type      text        NOT NULL,
    -- partition and offset are SQL keywords, hence the prefix.
    kafka_partition integer     NOT NULL,
    kafka_offset    bigint      NOT NULL,
    payload         jsonb       NOT NULL,
    received_at     timestamptz NOT NULL
);
