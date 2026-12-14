INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT p.role, p.revision + 1,
    jsonb_set(p.settings, '{tools}', (p.settings -> 'tools') || '["build_report"]'::jsonb),
    'system'
FROM ai_role_policy p
WHERE p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = p.role)
  AND (p.settings -> 'tools') ? 'run_sql'
  AND NOT (p.settings -> 'tools') ? 'build_report';

UPDATE ai_prompt
SET parts = jsonb_set(parts, '{formatting}', to_jsonb(replace(parts ->> 'formatting', '- A report or dashboard built with {{chartTool}} has 3 to 6 charts',
    '- For a report or dashboard on one of the topics of {{reportTool}}, call {{reportTool}} first with the report that fits and the period asked, then write each marker it returns alone on its own line after one sentence that says what that chart shows with its key number in **bold**.' || E'\n'
    || '- After {{reportTool}}, call {{chartTool}} only for what its report does not cover. An answer holds at most 6 charts; do not rebuild the charts {{reportTool}} lists as skipped.' || E'\n'
    || '- A report or dashboard built with {{chartTool}} has 3 to 6 charts')))
WHERE revision = 1
  AND NOT EXISTS (SELECT 1 FROM ai_prompt WHERE revision > 1)
  AND position('- A report or dashboard built with {{chartTool}} has 3 to 6 charts' IN parts ->> 'formatting') > 0
  AND position('{{reportTool}}' IN parts ->> 'formatting') = 0;
