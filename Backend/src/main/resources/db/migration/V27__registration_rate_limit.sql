CREATE TABLE registration_rate_windows (
    source_key varchar(64) NOT NULL,
    window_start timestamptz NOT NULL,
    attempts integer NOT NULL CHECK (attempts > 0),
    PRIMARY KEY (source_key, window_start)
);
CREATE INDEX ix_registration_rate_window_start ON registration_rate_windows(window_start);
