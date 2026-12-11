CREATE TABLE process_lock (
    name text PRIMARY KEY
);

INSERT INTO process_lock (name) VALUES ('people-directory');

CREATE INDEX outbox_event_pending_idx ON outbox_event (sent_at, next_attempt_at, created_at);

DROP INDEX outbox_event_due_idx;
