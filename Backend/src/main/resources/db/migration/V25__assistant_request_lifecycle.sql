CREATE TABLE assistant_requests (
    conversation_id uuid NOT NULL REFERENCES assistant_conversations(id) ON DELETE CASCADE,
    request_id uuid NOT NULL,
    user_message_id bigint NOT NULL UNIQUE REFERENCES assistant_messages(id) ON DELETE CASCADE,
    reply_message_id bigint UNIQUE REFERENCES assistant_messages(id) ON DELETE CASCADE,
    state varchar(12) NOT NULL CHECK (state IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    attempt integer NOT NULL CHECK (attempt > 0),
    lease_until timestamptz NOT NULL,
    PRIMARY KEY (conversation_id, request_id),
    CHECK ((state = 'COMPLETED') = (reply_message_id IS NOT NULL))
);

CREATE TABLE assistant_usage_events (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    started_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX ix_assistant_usage_user_time ON assistant_usage_events(user_id, started_at);
CREATE INDEX ix_assistant_usage_time ON assistant_usage_events(started_at);

-- Preserve the active part of the former rate-limit window during an upgrade.
INSERT INTO assistant_usage_events(user_id, started_at)
SELECT c.owner_id, m.created_at
FROM assistant_messages m JOIN assistant_conversations c ON c.id = m.conversation_id
WHERE m.speaker = 'user' AND m.created_at > now() - interval '1 minute';
