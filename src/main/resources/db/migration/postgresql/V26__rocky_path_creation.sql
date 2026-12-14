INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT p.role, p.revision + 1,
    jsonb_set(p.settings, '{tools}', (p.settings -> 'tools') || '["create_path"]'::jsonb),
    'system'
FROM ai_role_policy p
WHERE p.role = 'training'
  AND p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = p.role)
  AND (p.settings -> 'tools') ? 'list_learning_paths'
  AND NOT EXISTS (SELECT 1 FROM ai_role_policy WHERE role = p.role AND published_by <> 'system');
