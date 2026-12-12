UPDATE ai_prompt
SET parts = jsonb_set(parts, '{identity}', to_jsonb(replace(parts ->> 'identity', 'You are the Lighthouse investigation assistant', 'You are Rocky, the Lighthouse investigation assistant')))
WHERE revision = 1
  AND NOT EXISTS (SELECT 1 FROM ai_prompt WHERE revision > 1)
  AND position('You are the Lighthouse investigation assistant' IN parts ->> 'identity') > 0;
