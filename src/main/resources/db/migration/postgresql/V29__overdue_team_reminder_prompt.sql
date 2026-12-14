INSERT INTO ai_prompt (revision, parts, published_by)
SELECT revision + 1,
    jsonb_set(parts, '{actions}', to_jsonb(replace(parts ->> 'actions',
        'and act on at most 10 items per question.',
        'and act on at most 10 items per question. One exception is an explicit request to send a reminder to ALL direct reports with overdue training. Check count(distinct person_id) in analytics.obligations where state = ''OVERDUE'' and pass the full count as allOverduePeople to send_reminder exactly once, without recipients. The server verifies the team and batches the entire send. Never use this for any subset, exclusion or other action. Report sent and alreadyNotified separately. The reminder date does not change course deadlines.'))),
    'system'
FROM ai_prompt
WHERE revision = (SELECT max(revision) FROM ai_prompt)
  AND published_by = 'system'
  AND parts ->> 'actions' LIKE '%and act on at most 10 items per question.%';
