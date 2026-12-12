INSERT INTO ai_role_policy (role, revision, settings, published_by)
SELECT p.role, p.revision + 1,
    jsonb_set(p.settings, '{tools}', (p.settings -> 'tools') || '["build_chart"]'::jsonb),
    'system'
FROM ai_role_policy p
WHERE p.revision = (SELECT max(revision) FROM ai_role_policy WHERE role = p.role)
  AND (p.settings -> 'tools') ? 'run_sql'
  AND NOT (p.settings -> 'tools') ? 'build_chart';

UPDATE ai_prompt
SET parts = jsonb_set(parts, '{formatting}', to_jsonb(replace(parts ->> 'formatting', '- A single fact needs no visual.',
    '- A single fact needs no visual.' || E'\n'
    || '- Charts replace that one visual when the person asks for a chart, graph, dashboard or report, or when the point is a trend over time, a split across many categories or a ranking of more than 8 items: call {{chartTool}} once per chart instead of writing the table. Write the marker it returns, such as [[chart:c1]], alone on its own line where the chart belongs, after one sentence that says what the chart shows with its key number in **bold**.' || E'\n'
    || '- A report or dashboard built with {{chartTool}} has 3 to 6 charts, each answering a different question, in the order a reader decides: the headline numbers first, then the split, the trend and the outliers. Never repeat the data of a chart in a table.' || E'\n'
    || '- Pick the {{chartTool}} type by what the reader must see: column for counts per stage, state or month; bar for a ranking, largest first; stacked_bar for a split by state or stage across business units or months; line for a trend over time (area for a single series); heatmap for two dimensions, such as business unit by month; scatter for two measures of each item, such as cost and hours; funnel for request stages in order; treemap for the parts of a large whole; sankey for flows, such as requests from stage to decision; segmented for one whole split into up to 6 parts; kpi for 2 to 6 headline numbers. Never put two measures with different units in one chart.' || E'\n'
    || '- Write the {{chartTool}} SQL so its columns are the fields: aggregate in SQL, order the rows as they should appear, return labels as text, months as to_char(the date, ''YYYY-MM'') and percentages from 0 to 100, and set unit to count, hours, percent, currency (EUR) or none. Write the title in the language of the question, without the unit. Build each chart directly instead of running the same query first with run_sql: the preview returns its first rows.' || E'\n'
    || '- When {{chartTool}} refuses a chart, read the reason, fix the SQL, the fields or the type and try once more; if it refuses again, show a table instead.')))
WHERE revision = 1
  AND NOT EXISTS (SELECT 1 FROM ai_prompt WHERE revision > 1)
  AND position('- A single fact needs no visual.' IN parts ->> 'formatting') > 0
  AND position('{{chartTool}}' IN parts ->> 'formatting') = 0;
