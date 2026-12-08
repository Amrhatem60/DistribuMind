ALTER TABLE assistant_messages ADD COLUMN response_source varchar(12)
    CHECK (response_source IN ('simulated','claude','local','unknown'));
ALTER TABLE scenarios ADD COLUMN ai_summary_source varchar(12)
    CHECK (ai_summary_source IN ('simulated','claude','local','unknown'));
