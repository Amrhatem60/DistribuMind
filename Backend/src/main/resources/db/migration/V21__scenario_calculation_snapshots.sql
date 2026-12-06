ALTER TABLE scenarios ADD COLUMN formula_version varchar(40);
ALTER TABLE scenarios ADD COLUMN baseline_snapshot jsonb;
ALTER TABLE scenarios ADD COLUMN assumptions jsonb;
ALTER TABLE scenarios ADD COLUMN limitations jsonb;
ALTER TABLE scenario_results ADD COLUMN unit varchar(40);
CREATE INDEX ix_scenario_results_scenario ON scenario_results(scenario_id);
