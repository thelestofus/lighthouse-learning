WITH actions(role, tools) AS (
    VALUES
        ('employee', ARRAY['accept_recommendations', 'enrol_course', 'request_training', 'register_certification',
            'mark_notifications_read']),
        ('manager', ARRAY['decide_request', 'accept_recommendations', 'enrol_course', 'send_reminder', 'assign_course',
            'request_training', 'register_certification', 'mark_notifications_read']),
        ('training', ARRAY['decide_request', 'decide_certification', 'accept_recommendations', 'enrol_course',
            'assign_course', 'request_training', 'register_certification', 'mark_notifications_read', 'create_course',
            'update_course', 'deactivate_course', 'update_notification_settings', 'set_approvers']),
        ('finance', ARRAY['decide_request', 'mark_notifications_read'])
), defaults AS (
    SELECT p.*, ARRAY(
        SELECT tool FROM unnest(a.tools) AS tool
        WHERE NOT (p.settings -> 'tools') ? tool
    ) AS missing
    FROM ai_role_policy p
    JOIN actions a ON a.role = p.role
    WHERE p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = p.role)
      AND NOT EXISTS (SELECT 1 FROM ai_role_policy WHERE role = p.role AND published_by <> 'system')
)
INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT role, revision + 1, jsonb_set(settings, '{tools}', (settings -> 'tools') || to_jsonb(missing)), 'system'
FROM defaults
WHERE cardinality(missing) > 0;
