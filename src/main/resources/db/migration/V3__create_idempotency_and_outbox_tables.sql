CREATE TABLE idempotency_key (
    account_id      uuid         NOT NULL REFERENCES account (id),
    key             uuid         NOT NULL,
    operation       varchar(50)  NOT NULL,
    request_hash    bytea        NOT NULL,
    status          varchar(20)  NOT NULL,
    response_status smallint,
    response_body   jsonb,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_idempotency_key PRIMARY KEY (account_id, key),
    CONSTRAINT ck_idempotency_key_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ck_idempotency_key_completed
    CHECK (status <> 'COMPLETED' OR response_status IS NOT NULL)
);

CREATE INDEX idx_idempotency_key_created_at ON idempotency_key (created_at);

CREATE TABLE outbox_task (
    id              uuid         PRIMARY KEY,
    type            varchar(30)  NOT NULL,
    reference_id    uuid         NOT NULL,
    dedup_key       varchar(120) NOT NULL,
    status          varchar(20)  NOT NULL,
    attempts        integer      NOT NULL DEFAULT 0,
    next_attempt_at timestamptz  NOT NULL DEFAULT now(),
    claimed_at      timestamptz,
    last_error      varchar(500),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    completed_at    timestamptz,
    CONSTRAINT uq_outbox_task_dedup_key UNIQUE (dedup_key),
    CONSTRAINT ck_outbox_task_type CHECK (type IN
                                       ('ISSUE_INVOICE', 'SEND_TICKETS_EMAIL', 'PROCESS_REFUND',
                                        'ISSUE_ADJUSTMENT_NOTE', 'SEND_REFUND_NOTICE')),
    CONSTRAINT ck_outbox_task_status CHECK (status IN ('PENDING', 'PROCESSING', 'DONE', 'FAILED')),
    CONSTRAINT ck_outbox_task_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_outbox_pending ON outbox_task (next_attempt_at) WHERE status = 'PENDING';