ALTER TABLE certification ADD COLUMN validated_on date;

UPDATE certification SET decided_at = NULL WHERE decided_by_person_id IS NULL AND decided_at IS NOT NULL;

UPDATE certification SET validated_on = (decided_at AT TIME ZONE 'UTC')::date
WHERE state IN ('VALIDATED', 'EXPIRED') AND decided_by_person_id IS NOT NULL AND decided_at IS NOT NULL;

INSERT INTO outbox_event (id, event_type, payload, correlation_id, created_at, attempts, next_attempt_at)
SELECT gen_random_uuid(),
    CASE c.state WHEN 'VALIDATED' THEN 'learning.certification.validated' ELSE 'learning.certification.expired' END,
    jsonb_build_object('certificationId', c.certification_id, 'personId', c.person_id, 'emailKey', p.email_key,
        'name', c.name, 'issuer', c.issuer, 'obtainedDate', c.obtained_date, 'expirationDate', c.expiration_date,
        'roleRelevant', c.role_relevant, 'validationState', c.state, 'renewsCertificationId', c.renews_certification_id,
        'validatedOn', c.validated_on)::text,
    'migration-v15-validated-on', now(), 0, now()
FROM certification c LEFT JOIN person_directory p ON p.person_id = c.person_id
WHERE c.validated_on IS NOT NULL;

ALTER TABLE training_request ALTER COLUMN course_id DROP NOT NULL;
ALTER TABLE training_request ADD COLUMN certification_id text REFERENCES certification (certification_id);
ALTER TABLE training_request ADD CONSTRAINT training_request_single_target
    CHECK ((course_id IS NULL) <> (certification_id IS NULL));

CREATE UNIQUE INDEX training_request_certification_idx ON training_request (certification_id) WHERE certification_id IS NOT NULL;
CREATE INDEX certification_renews_idx ON certification (renews_certification_id) WHERE renews_certification_id IS NOT NULL;
