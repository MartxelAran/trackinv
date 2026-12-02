-- Additive migration for existing installations; development ddl-auto=update also adds these columns.
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS goal_amount NUMERIC(18,2);
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS goal_date DATE;
ALTER TABLE portfolios ADD COLUMN IF NOT EXISTS goal_currency VARCHAR(3);
ALTER TABLE assets ADD COLUMN IF NOT EXISTS target_weight NUMERIC(5,2);
