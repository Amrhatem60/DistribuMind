ALTER TABLE credit_notes ADD COLUMN created_at timestamptz;
ALTER TABLE credit_notes ALTER COLUMN created_at SET DEFAULT now();
