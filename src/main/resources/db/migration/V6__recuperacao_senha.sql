CREATE TABLE token_recuperacao_senha (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuaria_id UUID NOT NULL REFERENCES usuaria(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    expira_em TIMESTAMPTZ NOT NULL,
    usado_em TIMESTAMPTZ,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_token_recuperacao_hash UNIQUE (token_hash)
);

CREATE INDEX idx_token_recuperacao_usuaria ON token_recuperacao_senha(usuaria_id, criado_em DESC);
CREATE INDEX idx_token_recuperacao_expira ON token_recuperacao_senha(expira_em);
