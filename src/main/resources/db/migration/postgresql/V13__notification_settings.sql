CREATE TABLE notification_settings (
    id smallint PRIMARY KEY CHECK (id = 1),
    transition_frequency text NOT NULL CHECK (transition_frequency IN ('IMMEDIATE', 'DAILY')),
    changed_by text,
    changed_at timestamptz,
    version bigint NOT NULL DEFAULT 0
);

INSERT INTO notification_settings (id, transition_frequency) VALUES (1, 'IMMEDIATE');

CREATE TABLE notification_digest_item (
    id uuid PRIMARY KEY,
    recipient_person_id uuid NOT NULL,
    type text NOT NULL,
    params text NOT NULL,
    source_event_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    digested_at timestamptz,
    CONSTRAINT notification_digest_item_source_unique UNIQUE (recipient_person_id, type, source_event_id)
);

CREATE INDEX notification_digest_item_pending_idx ON notification_digest_item (created_at, id) WHERE digested_at IS NULL;
