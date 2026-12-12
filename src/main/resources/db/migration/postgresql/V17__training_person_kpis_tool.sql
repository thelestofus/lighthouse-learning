INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT p.role, p.revision + 1,
    jsonb_set(p.settings, '{tools}', (p.settings -> 'tools') || '["get_person_kpis"]'::jsonb),
    'system'
FROM ai_role_policy p
WHERE p.role = 'training'
  AND p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = 'training')
  AND NOT (p.settings -> 'tools') ? 'get_person_kpis';
