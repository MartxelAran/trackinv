-- Additive cache metadata only; does not modify recorded investments or price rows.
ALTER TABLE market_symbol_metadata ADD COLUMN IF NOT EXISTS history_warning VARCHAR(500);
