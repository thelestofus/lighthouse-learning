CREATE TABLE assistant_usage (
    id uuid PRIMARY KEY,
    turn_id uuid,
    conversation_id uuid,
    role text NOT NULL,
    asked_at timestamptz NOT NULL,
    mode text,
    tier text,
    model text,
    effort text,
    input_tokens bigint,
    cached_input_tokens bigint,
    output_tokens bigint,
    reasoning_output_tokens bigint,
    tool_calls int,
    duration_ms bigint,
    outcome text NOT NULL CHECK (outcome IN ('answered', 'refused', 'failed', 'rate_limited')),
    question_preview text NOT NULL CHECK (char_length(question_preview) <= 120)
);

CREATE INDEX assistant_usage_asked_at_idx ON assistant_usage (asked_at);
