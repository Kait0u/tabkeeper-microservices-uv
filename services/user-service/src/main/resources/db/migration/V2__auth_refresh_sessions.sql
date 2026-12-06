CREATE TABLE refresh_sessions
(
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);

CREATE INDEX ix_refresh_sessions_user_id ON refresh_sessions (user_id);

CREATE TABLE refresh_tokens
(
    token_hash VARCHAR(64) PRIMARY KEY,
    session_id UUID    NOT NULL REFERENCES refresh_sessions (id) ON DELETE CASCADE,
    consumed   BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX ix_refresh_tokens_session_id ON refresh_tokens (session_id);
