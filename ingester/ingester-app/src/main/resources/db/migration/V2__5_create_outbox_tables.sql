-- The namastack outbox tables (design D9): namastack 2.0.0's Postgres schema (schema/postgres/outbox-tables.sql),
-- with every table and index prefixed ingester_ to match namastack.outbox.jdbc.table-prefix. Flyway owns the schema,
-- so IF NOT EXISTS is dropped: a clash fails the migration instead of being skipped.

CREATE TABLE ingester_outbox_record
(
    id             VARCHAR(255)             NOT NULL,
    status         VARCHAR(20)              NOT NULL,
    record_key     VARCHAR(255)             NOT NULL,
    record_type    VARCHAR(255)             NOT NULL,
    payload        TEXT                     NOT NULL,
    context        TEXT,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at   TIMESTAMP WITH TIME ZONE,
    failure_count  INT                      NOT NULL,
    failure_reason VARCHAR(1000),
    next_retry_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    partition_no   INTEGER                  NOT NULL,
    handler_id     VARCHAR(1000)            NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE ingester_outbox_instance
(
    instance_id    VARCHAR(255) PRIMARY KEY,
    hostname       VARCHAR(255)             NOT NULL,
    port           INTEGER                  NOT NULL,
    status         VARCHAR(50)              NOT NULL,
    started_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    last_heartbeat TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE ingester_outbox_partition
(
    partition_number INTEGER PRIMARY KEY,
    instance_id      VARCHAR(255),
    version          BIGINT                   NOT NULL DEFAULT 0,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_ingester_outbox_record_status_created_id
    ON ingester_outbox_record (status, created_at, id) INCLUDE (partition_no, next_retry_at, record_key);

CREATE INDEX idx_ingester_outbox_record_key_completed_created_id
    ON ingester_outbox_record (record_key, completed_at, created_at, id);

CREATE INDEX idx_ingester_outbox_record_status_retry_partition
    ON ingester_outbox_record (status, next_retry_at) INCLUDE (partition_no);

CREATE INDEX idx_ingester_outbox_record_status_partition
    ON ingester_outbox_record (status, partition_no);

CREATE INDEX idx_ingester_outbox_instance_status_heartbeat
    ON ingester_outbox_instance (status, last_heartbeat);

CREATE INDEX idx_ingester_outbox_instance_last_heartbeat
    ON ingester_outbox_instance (last_heartbeat);

CREATE INDEX idx_ingester_outbox_instance_status
    ON ingester_outbox_instance (status);

CREATE INDEX idx_ingester_outbox_partition_instance_id
    ON ingester_outbox_partition (instance_id);
