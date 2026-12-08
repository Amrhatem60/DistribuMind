CREATE TABLE assistant_conversations (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_assistant_conversations_owner ON assistant_conversations(owner_id, updated_at DESC);

CREATE TABLE assistant_messages (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id uuid NOT NULL REFERENCES assistant_conversations(id) ON DELETE CASCADE,
    speaker varchar(12) NOT NULL CHECK (speaker IN ('user','assistant')),
    body varchar(12000) NOT NULL,
    simulated boolean NOT NULL DEFAULT false,
    metrics jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_assistant_messages_conversation ON assistant_messages(conversation_id, id);
