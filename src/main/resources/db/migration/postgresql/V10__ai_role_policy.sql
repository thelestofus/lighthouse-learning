CREATE TABLE ai_role_policy (
    role text NOT NULL CHECK (role IN ('employee', 'manager', 'training', 'finance')),
    revision integer NOT NULL CHECK (revision >= 0),
    settings jsonb NOT NULL,
    published_by text NOT NULL,
    published_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (role, revision)
);

INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT role, 0,
    jsonb_build_object('enabled', true, 'model', 'default', 'prompt', '', 'skills', skills,
        'tools', ARRAY['list_views', 'describe_view', 'run_sql', 'get_evidence']),
    'system'
FROM (VALUES
    ('employee', ARRAY['ACCEPT_RECOMMENDATIONS']),
    ('manager', ARRAY['REMINDER', 'REQUEST_DECISIONS']),
    ('training', ARRAY['CERTIFICATION_REVIEW', 'REQUEST_DECISIONS']),
    ('finance', ARRAY['PAID_REQUEST_REVIEW', 'REQUEST_DECISIONS'])
) AS defaults(role, skills);
