CREATE TABLE certification (
    certification_id text PRIMARY KEY,
    person_id uuid NOT NULL,
    name text NOT NULL,
    issuer text NOT NULL,
    obtained_date date NOT NULL,
    expiration_date date NOT NULL,
    role_relevant boolean NOT NULL,
    paid boolean NOT NULL,
    cost_eur numeric(12, 2) NOT NULL,
    state text NOT NULL,
    evidence_reference text,
    evidence_object_key text,
    evidence_sha256 text,
    evidence_content_type text,
    evidence_file_name text,
    renews_certification_id text REFERENCES certification (certification_id),
    decided_by_person_id uuid,
    decided_at timestamptz,
    decision_comment text,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT certification_has_evidence CHECK (evidence_reference IS NOT NULL OR evidence_object_key IS NOT NULL)
);

CREATE INDEX certification_person_idx ON certification (person_id, created_at DESC);
CREATE INDEX certification_state_expiration_idx ON certification (state, expiration_date);

CREATE TABLE assignment (
    assignment_id text PRIMARY KEY,
    person_id uuid NOT NULL,
    course_id text NOT NULL REFERENCES course (course_id),
    type text NOT NULL,
    assigned_by_person_id uuid,
    assigned_date date NOT NULL,
    target_date date,
    state text NOT NULL,
    created_at timestamptz NOT NULL,
    version bigint NOT NULL,
    CONSTRAINT assignment_person_course_type_unique UNIQUE (person_id, course_id, type),
    CONSTRAINT assignment_mandatory_target CHECK (type <> 'MANDATORY' OR target_date IS NOT NULL)
);

CREATE INDEX assignment_person_idx ON assignment (person_id, created_at DESC);
CREATE INDEX assignment_course_idx ON assignment (course_id);

CREATE TABLE learning_path (
    path_id text PRIMARY KEY,
    name text NOT NULL
);

CREATE TABLE learning_path_module (
    path_id text NOT NULL REFERENCES learning_path (path_id),
    module_id text NOT NULL,
    course_id text NOT NULL,
    mandatory boolean NOT NULL,
    sequence integer NOT NULL,
    PRIMARY KEY (path_id, module_id)
);

CREATE TABLE path_assignment (
    path_assignment_id text PRIMARY KEY,
    person_id uuid NOT NULL,
    path_id text NOT NULL REFERENCES learning_path (path_id),
    assigned_date date NOT NULL,
    target_date date,
    created_at timestamptz NOT NULL,
    CONSTRAINT path_assignment_person_path_unique UNIQUE (person_id, path_id)
);

CREATE INDEX path_assignment_path_idx ON path_assignment (path_id);

CREATE TABLE module_completion (
    person_id uuid NOT NULL,
    course_id text NOT NULL,
    activity_id text NOT NULL,
    completed_on date NOT NULL,
    PRIMARY KEY (person_id, course_id, activity_id)
);

CREATE TABLE platform_access (
    access_id text PRIMARY KEY,
    person_id uuid NOT NULL,
    platform text NOT NULL,
    state text NOT NULL,
    renewal_date date,
    CONSTRAINT platform_access_person_platform_unique UNIQUE (person_id, platform)
);
