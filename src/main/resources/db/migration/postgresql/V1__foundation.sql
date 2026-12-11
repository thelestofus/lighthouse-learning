CREATE TABLE audit_event (
    id uuid PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    actor_subject text NOT NULL,
    actor_username text NOT NULL,
    actor_role text NOT NULL,
    action text NOT NULL,
    target_type text NOT NULL,
    target_id text NOT NULL,
    outcome text NOT NULL,
    correlation_id text NOT NULL,
    details text NOT NULL
);

CREATE INDEX audit_event_target_idx ON audit_event (target_type, target_id);
CREATE INDEX audit_event_occurred_idx ON audit_event (occurred_at);

CREATE TABLE outbox_event (
    id uuid PRIMARY KEY,
    event_type text NOT NULL,
    payload text NOT NULL,
    correlation_id text NOT NULL,
    created_at timestamptz NOT NULL,
    attempts integer NOT NULL,
    next_attempt_at timestamptz NOT NULL,
    sent_at timestamptz,
    last_error_class text
);

CREATE INDEX outbox_event_due_idx ON outbox_event (next_attempt_at, created_at);

CREATE TABLE processed_event (
    event_id uuid PRIMARY KEY,
    event_type text NOT NULL,
    processed_at timestamptz NOT NULL
);

CREATE TABLE person_directory (
    person_id uuid PRIMARY KEY,
    email_key text NOT NULL,
    display_name text NOT NULL,
    active boolean NOT NULL,
    category text,
    primary_bu text,
    manager_person_id uuid,
    run_id uuid NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE UNIQUE INDEX person_directory_email_key_idx ON person_directory (email_key);
CREATE INDEX person_directory_manager_idx ON person_directory (manager_person_id);

CREATE TABLE notification (
    id uuid PRIMARY KEY,
    recipient_person_id uuid NOT NULL,
    type text NOT NULL,
    params text NOT NULL,
    source_event_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    read_at timestamptz,
    CONSTRAINT notification_source_unique UNIQUE (recipient_person_id, type, source_event_id)
);

CREATE INDEX notification_recipient_idx ON notification (recipient_person_id, created_at DESC);
