CREATE TABLE reminder (
    id uuid PRIMARY KEY,
    manager_person_id uuid NOT NULL,
    message text NOT NULL,
    due_by date NOT NULL,
    created_at timestamptz NOT NULL,
    idempotency_key text NOT NULL
);

CREATE INDEX reminder_manager_idx ON reminder (manager_person_id, created_at DESC);

CREATE TABLE reminder_recipient (
    reminder_id uuid NOT NULL REFERENCES reminder (id),
    person_id uuid NOT NULL,
    courses text NOT NULL,
    PRIMARY KEY (reminder_id, person_id)
);
