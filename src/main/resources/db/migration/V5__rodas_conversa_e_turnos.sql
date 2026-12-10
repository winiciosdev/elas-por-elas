CREATE TABLE roda_mensagem (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    roda_slug VARCHAR(40) NOT NULL,
    autora_apelido VARCHAR(60) NOT NULL,
    moderacao BOOLEAN NOT NULL DEFAULT FALSE,
    texto TEXT NOT NULL,
    apoios INTEGER NOT NULL DEFAULT 0,
    sinal_risco VARCHAR(30),
    risco_acompanhado BOOLEAN NOT NULL DEFAULT FALSE,
    removida BOOLEAN NOT NULL DEFAULT FALSE,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_roda_slug CHECK (roda_slug IN ('acolhimento', 'recomecos', 'maternidade', 'autoestima')),
    CONSTRAINT ck_roda_risco CHECK (sinal_risco IS NULL OR sinal_risco IN ('PERIGO_AGORA', 'RISCO_VIDA'))
);

CREATE TABLE roda_denuncia (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mensagem_id UUID NOT NULL REFERENCES roda_mensagem(id) ON DELETE CASCADE,
    motivo VARCHAR(120) NOT NULL,
    decisao VARCHAR(30),
    decidido_por VARCHAR(255),
    decidido_em TIMESTAMPTZ,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_roda_denuncia_decisao CHECK (decisao IS NULL OR decisao IN ('REMOVER', 'BLOQUEAR', 'MANTER'))
);

CREATE TABLE turno_moderacao (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dia_semana VARCHAR(30) NOT NULL,
    horario VARCHAR(40) NOT NULL,
    ordem INTEGER NOT NULL DEFAULT 0,
    vagas INTEGER NOT NULL DEFAULT 2,
    CONSTRAINT uk_turno_dia_horario UNIQUE (dia_semana, horario)
);

CREATE TABLE turno_moderacao_inscricao (
    turno_id UUID NOT NULL REFERENCES turno_moderacao(id) ON DELETE CASCADE,
    usuaria_email VARCHAR(255) NOT NULL,
    PRIMARY KEY (turno_id, usuaria_email)
);

CREATE INDEX idx_roda_mensagem_slug_criado ON roda_mensagem(roda_slug, criado_em);
CREATE INDEX idx_roda_denuncia_decisao ON roda_denuncia(decisao, criado_em);

INSERT INTO roda_mensagem (roda_slug, autora_apelido, moderacao, texto) VALUES
 ('acolhimento', 'Moderação', TRUE, 'Bem-vinda à roda de Acolhimento 💜 Aqui você pode falar no seu tempo. Lembre-se: use só o apelido e não compartilhe dados pessoais.'),
 ('recomecos', 'Moderação', TRUE, 'Esta roda é para celebrar recomeços, dos grandes aos pequenos.'),
 ('maternidade', 'Moderação', TRUE, 'Roda para mães trocarem experiências. Não compartilhe nomes ou escolas das crianças.'),
 ('autoestima', 'Moderação', TRUE, 'Que tal começar dizendo uma coisa que você gosta em você?');

INSERT INTO turno_moderacao (dia_semana, horario, ordem, vagas) VALUES
 ('Segunda', '19h às 21h', 1, 2),
 ('Terça', '19h às 21h', 2, 2),
 ('Quarta', '12h às 14h', 3, 2),
 ('Quinta', '19h às 21h', 4, 2),
 ('Sábado', '10h às 12h', 5, 2)
ON CONFLICT (dia_semana, horario) DO NOTHING;
