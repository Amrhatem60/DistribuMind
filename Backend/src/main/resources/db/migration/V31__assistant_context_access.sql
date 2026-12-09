-- Legacy conversations have no role provenance. Manager can read every existing context type.
ALTER TABLE assistant_conversations ADD COLUMN manager_required boolean NOT NULL DEFAULT true;
ALTER TABLE assistant_conversations ALTER COLUMN manager_required SET DEFAULT false;
