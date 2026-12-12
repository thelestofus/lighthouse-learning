CREATE TABLE assistant_conversation (
    id uuid PRIMARY KEY,
    owner_person_id uuid NOT NULL,
    title text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX assistant_conversation_owner_idx ON assistant_conversation (owner_person_id, updated_at DESC, id);

CREATE TABLE assistant_turn (
    id uuid PRIMARY KEY,
    conversation_id uuid NOT NULL REFERENCES assistant_conversation (id),
    sequence int NOT NULL,
    question text NOT NULL,
    answer text NOT NULL,
    asked_at timestamptz NOT NULL,
    UNIQUE (conversation_id, sequence)
);
