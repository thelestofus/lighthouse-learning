ALTER TABLE learning_path ADD COLUMN revision bigint NOT NULL DEFAULT 0;

INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT p.role, p.revision + 1,
    jsonb_set(p.settings, '{tools}', (p.settings -> 'tools') || '["list_learning_paths", "assign_path"]'::jsonb),
    'system'
FROM ai_role_policy p
WHERE p.role IN ('training', 'manager')
  AND p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = p.role)
  AND (p.settings -> 'tools') ? 'assign_course'
  AND NOT EXISTS (SELECT 1 FROM ai_role_policy WHERE role = p.role AND published_by <> 'system');
