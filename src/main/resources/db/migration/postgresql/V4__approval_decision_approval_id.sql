ALTER TABLE approval_decision ADD COLUMN approval_id text;

CREATE UNIQUE INDEX approval_decision_approval_id_idx ON approval_decision (approval_id);
