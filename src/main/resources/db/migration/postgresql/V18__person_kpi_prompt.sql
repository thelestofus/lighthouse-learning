UPDATE ai_prompt
SET parts = jsonb_set(parts, '{investigation}', to_jsonb((parts ->> 'investigation') || E'\n' || '- Indicators of one person (hours, average hours, participations, distinct courses, training status, compliance): answer with the values returned by get_person_kpis, which are the dashboard figures for its reporting interval, and state that interval. Do not lead with totals computed from activities over another period; mention them only when the person asks for them.'))
WHERE revision = 1
  AND NOT EXISTS (SELECT 1 FROM ai_prompt WHERE revision > 1)
  AND position('get_person_kpis' IN parts ->> 'investigation') = 0;
