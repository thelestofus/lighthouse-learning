CREATE TABLE course (
    course_id text PRIMARY KEY,
    provider text,
    provider_content_id text,
    title text NOT NULL,
    category text,
    duration_hours numeric(8, 2),
    cost_eur numeric(12, 2) NOT NULL,
    active boolean NOT NULL,
    external_url text,
    version bigint NOT NULL,
    CONSTRAINT course_active_complete CHECK (NOT active OR (provider IS NOT NULL AND external_url IS NOT NULL))
);

CREATE INDEX course_provider_idx ON course (provider);

CREATE TABLE training_request (
    request_id text PRIMARY KEY,
    requester_person_id uuid NOT NULL,
    course_id text NOT NULL REFERENCES course (course_id),
    request_date date NOT NULL,
    cost_eur numeric(12, 2) NOT NULL,
    currency text NOT NULL,
    paid boolean NOT NULL,
    justification text NOT NULL,
    state text NOT NULL,
    stage text,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL
);

CREATE INDEX training_request_requester_idx ON training_request (requester_person_id, created_at DESC);
CREATE INDEX training_request_state_stage_idx ON training_request (state, stage, updated_at);
CREATE INDEX training_request_course_idx ON training_request (course_id);

CREATE TABLE approval_decision (
    id uuid PRIMARY KEY,
    request_id text NOT NULL REFERENCES training_request (request_id),
    sequence integer NOT NULL,
    stage text NOT NULL,
    decision text NOT NULL,
    decider_person_id uuid,
    decider_role text NOT NULL,
    comment text,
    decided_at timestamptz NOT NULL,
    CONSTRAINT approval_decision_sequence_unique UNIQUE (request_id, sequence)
);

CREATE INDEX approval_decision_stage_idx ON approval_decision (stage, decider_person_id);

CREATE TABLE approver (
    stage text NOT NULL,
    person_id uuid NOT NULL,
    PRIMARY KEY (stage, person_id)
);

CREATE TABLE idempotency_key (
    subject text NOT NULL,
    idempotency_key text NOT NULL,
    request_id text NOT NULL,
    response text NOT NULL,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (subject, idempotency_key, request_id)
);
