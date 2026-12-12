ALTER TABLE notification ADD COLUMN recipient_role text
    CONSTRAINT notification_recipient_role_check CHECK (recipient_role IN ('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE'));

UPDATE notification n SET recipient_role = coalesce(
    (SELECT decision.stage FROM approval_decision decision
        WHERE decision.request_id = n.params::jsonb ->> 'requestId' AND decision.decided_at > n.created_at
        ORDER BY decision.sequence LIMIT 1),
    (SELECT request.stage FROM training_request request WHERE request.request_id = n.params::jsonb ->> 'requestId'))
WHERE n.type = 'APPROVAL_PENDING';

ALTER TABLE notification DROP CONSTRAINT notification_source_unique;

CREATE UNIQUE INDEX notification_source_unique_idx
    ON notification (recipient_person_id, type, source_event_id, coalesce(recipient_role, ''));
