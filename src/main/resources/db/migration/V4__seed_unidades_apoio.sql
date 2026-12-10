-- Seed inicial de pontos de apoio (unidades públicas) em Pernambuco.
-- Idempotente por nome para evitar duplicidade caso a unidade já tenha sido cadastrada manualmente.

WITH novas_unidades(
    nome, descricao, cidade, bairro, endereco, telefone, site,
    categoria, horario_funcionamento, modalidades, latitude, longitude
) AS (
    VALUES
        (
            'Delegacia Especializada de Atendimento à Mulher (DEAM Santo Amaro)',
            'Registro de ocorrência, investigação e pedido de medidas protetivas. Atendimento 24 horas.',
            'Recife', 'Santo Amaro', 'Praça do Campo Santo, s/n', '(81) 3184-3352',
            'https://www.policiacivil.pe.gov.br',
            'DELEGACIA', '24 horas', 'PRESENCIAL,TELEFONE', -8.04820000, -34.87860000
        ),
        (
            'Centro de Referência Clarice Lispector',
            'Acolhimento, acompanhamento psicológico, assistência social e orientação jurídica gratuita.',
            'Recife', 'Boa Vista', 'Rua Bernardo Guimarães, 470', '(81) 3355-3008',
            'https://www2.recife.pe.gov.br',
            'CENTRO_REFERENCIA', 'Seg a sex, 8h às 17h', 'PRESENCIAL,TELEFONE,WHATSAPP', -8.05970000, -34.88930000
        ),
        (
            'Defensoria Pública — Núcleo de Defesa da Mulher (NUDEM)',
            'Orientação jurídica gratuita, divórcio, guarda, pensão alimentícia e acompanhamento de medidas protetivas.',
            'Recife', 'Boa Vista', 'Av. Manoel Borba, 640', '(81) 3182-3700',
            'https://www.defensoria.pe.def.br',
            'DEFENSORIA', 'Seg a sex, 8h às 14h', 'PRESENCIAL,TELEFONE', -8.06280000, -34.88380000
        ),
        (
            'Hospital da Mulher do Recife Dra. Mercês Pontes Cunha',
            'Atendimento de saúde da mulher, acolhimento multidisciplinar e urgência ginecológica e obstétrica.',
            'Recife', 'Curado', 'BR-101 Sul, Km 73', '(81) 2011-0100',
            'https://www2.recife.pe.gov.br',
            'SAUDE', '24 horas', 'PRESENCIAL,TELEFONE', -8.07510000, -34.96160000
        ),
        (
            'CRAS Boa Viagem',
            'Cadastro em benefícios sociais, programas de transferência de renda e encaminhamento para a rede de proteção.',
            'Recife', 'Boa Viagem', 'Rua Barão de Souza Leão, 425', '(81) 3355-4321',
            'https://www2.recife.pe.gov.br',
            'ASSISTENCIA', 'Seg a sex, 8h às 17h', 'PRESENCIAL,TELEFONE', -8.12190000, -34.90060000
        ),
        (
            'Centro Especializado de Atendimento à Mulher Márcia Dangremon',
            'Acolhimento psicossocial, escuta qualificada e orientação jurídica para mulheres em situação de violência.',
            'Olinda', 'Bairro Novo', 'Rua Maria Ramos, 131', '(81) 3429-2707',
            'https://www.olinda.pe.gov.br',
            'CENTRO_REFERENCIA', 'Seg a sex, 8h às 17h', 'PRESENCIAL,TELEFONE,WHATSAPP', -7.99710000, -34.84140000
        ),
        (
            'Delegacia Especializada de Atendimento à Mulher de Jaboatão',
            'Registro de boletim de ocorrência e solicitação de medidas protetivas de urgência.',
            'Jaboatão dos Guararapes', 'Prazeres', 'Estrada da Batalha, s/n', '(81) 3184-3445',
            'https://www.policiacivil.pe.gov.br',
            'DELEGACIA', 'Seg a sex, 8h às 18h', 'PRESENCIAL,TELEFONE', -8.16170000, -34.91820000
        ),
        (
            'Centro de Referência da Mulher Maria Bonita',
            'Atendimento psicológico, social e encaminhamento para a rede de proteção no Agreste.',
            'Caruaru', 'Maurício de Nassau', 'Rua José Mariano, 120', '(81) 3727-0210',
            'https://caruaru.pe.gov.br',
            'CENTRO_REFERENCIA', 'Seg a sex, 8h às 17h', 'PRESENCIAL,TELEFONE', -8.27360000, -35.97390000
        )
)
INSERT INTO unidade_apoio (
    nome, descricao, cidade, bairro, endereco, telefone, site,
    ativa, status, verificado_em, categoria, horario_funcionamento, modalidades, latitude, longitude
)
SELECT
    n.nome, n.descricao, n.cidade, n.bairro, n.endereco, n.telefone, n.site,
    TRUE, 'APROVADA', CURRENT_TIMESTAMP, n.categoria, n.horario_funcionamento, n.modalidades, n.latitude, n.longitude
FROM novas_unidades n
WHERE NOT EXISTS (
    SELECT 1 FROM unidade_apoio u WHERE u.nome = n.nome
);

WITH vinculos(unidade_nome, servico_codigo) AS (
    VALUES
        ('Delegacia Especializada de Atendimento à Mulher (DEAM Santo Amaro)', 'DELEGACIA'),
        ('Delegacia Especializada de Atendimento à Mulher (DEAM Santo Amaro)', 'VIOLENCIA_DOMESTICA'),
        ('Centro de Referência Clarice Lispector', 'PSICOLOGICO'),
        ('Centro de Referência Clarice Lispector', 'ASSISTENCIA_SOCIAL'),
        ('Centro de Referência Clarice Lispector', 'JURIDICO'),
        ('Centro de Referência Clarice Lispector', 'VIOLENCIA_DOMESTICA'),
        ('Defensoria Pública — Núcleo de Defesa da Mulher (NUDEM)', 'JURIDICO'),
        ('Defensoria Pública — Núcleo de Defesa da Mulher (NUDEM)', 'VIOLENCIA_DOMESTICA'),
        ('Hospital da Mulher do Recife Dra. Mercês Pontes Cunha', 'SAUDE_MULHER'),
        ('Hospital da Mulher do Recife Dra. Mercês Pontes Cunha', 'PSICOLOGICO'),
        ('CRAS Boa Viagem', 'ASSISTENCIA_SOCIAL'),
        ('CRAS Boa Viagem', 'APOIO_FINANCEIRO'),
        ('Centro Especializado de Atendimento à Mulher Márcia Dangremon', 'PSICOLOGICO'),
        ('Centro Especializado de Atendimento à Mulher Márcia Dangremon', 'ASSISTENCIA_SOCIAL'),
        ('Centro Especializado de Atendimento à Mulher Márcia Dangremon', 'JURIDICO'),
        ('Centro Especializado de Atendimento à Mulher Márcia Dangremon', 'VIOLENCIA_DOMESTICA'),
        ('Delegacia Especializada de Atendimento à Mulher de Jaboatão', 'DELEGACIA'),
        ('Delegacia Especializada de Atendimento à Mulher de Jaboatão', 'VIOLENCIA_DOMESTICA'),
        ('Centro de Referência da Mulher Maria Bonita', 'PSICOLOGICO'),
        ('Centro de Referência da Mulher Maria Bonita', 'ASSISTENCIA_SOCIAL'),
        ('Centro de Referência da Mulher Maria Bonita', 'VIOLENCIA_DOMESTICA')
)
INSERT INTO unidade_servico (unidade_id, tipo_servico_id)
SELECT u.id, ts.id
FROM vinculos v
JOIN unidade_apoio u ON u.nome = v.unidade_nome
JOIN tipo_servico ts ON ts.codigo = v.servico_codigo
ON CONFLICT (unidade_id, tipo_servico_id) DO NOTHING;
