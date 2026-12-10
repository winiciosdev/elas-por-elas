# Elas por Elas — Back-End (`Elas-por-Elas-Back`)

API REST em **Java 21**, **Spring Boot 3.5**, **Maven**, **PostgreSQL**, **Flyway**, **Spring Security** e **JWT**.

## Requisitos
- Java 21+
- Maven 3.9+
- PostgreSQL 15+ (via Docker Compose ou instalação local)

## 1. Configuração do ambiente local

```bash
cp .env.example .env
```

Ajuste as variáveis reais no arquivo `.env` (nunca versione `.env` no Git):

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/rede_apoio` | URL JDBC do PostgreSQL |
| `DB_USERNAME` | `rede_apoio_app` | Usuário do banco |
| `DB_PASSWORD` | `change-me` | Senha do banco |
| `JWT_SECRET` | *(obrigatória)* | Chave Base64 com mínimo de 32 bytes (`openssl rand -base64 32`) |
| `JWT_EXPIRATION_MINUTES` | `60` | Validade do JWT de acesso em minutos |
| `SERVER_PORT` | `8080` | Porta HTTP da API |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5500,http://127.0.0.1:5500` | Origens liberadas (separadas por vírgula) |
| `PASSWORD_RESET_BASE_URL` | `http://127.0.0.1:5500` | URL base do front-end usada no link de redefinição |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | `30` | Expiração do token de uso único (minutos) |
| `PASSWORD_RESET_RATE_LIMIT_MAX` | `5` | Máximo de solicitações de recuperação por janela (IP/e-mail) |
| `PASSWORD_RESET_RATE_LIMIT_WINDOW_MINUTES` | `15` | Janela do limite de tentativas (minutos) |
| `MAIL_HOST` | *(vazio)* | Host SMTP (ex.: `localhost` para Mailpit/SMTP de teste) |
| `MAIL_PORT` | `1025` | Porta SMTP |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(vazio)* | Credenciais SMTP (quando `MAIL_SMTP_AUTH=true`) |
| `MAIL_SMTP_AUTH` / `MAIL_SMTP_STARTTLS` | `false` | Autenticação e STARTTLS SMTP |
| `MAIL_FROM` | `nao-responder@elasporelas.org.br` | Remetente dos e-mails de redefinição |

## 2. Subir PostgreSQL, compilar e iniciar a API

```bash
docker compose up -d
mvn clean package
java -jar target/rede-apoio-1.0.0.jar
```

Na subida, o Flyway aplica automaticamente as migrations **V1 a V6**:
- `V1` estrutura base (`usuaria`, `endereco`, `unidade_apoio`, `tipo_servico`, `profissional_voluntaria`, `meu_apoio`)
- `V2` vínculo `profissional_unidade`
- `V3` integração com front-end (códigos de serviço, categorias, modalidades, lat/lng)
- `V4` seed de 8 unidades públicas de apoio em Pernambuco
- `V5` Roda de Conversa anônima (`roda_mensagem`, `roda_denuncia`, `turno_moderacao`)
- `V6` tokens seguros (hash SHA-256) de recuperação de senha (`token_recuperacao_senha`)

### Documentação e saúde
- Health: `GET http://localhost:8080/api/v1/health`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

## 3. Executar os testes de integração

Os testes rodam contra um PostgreSQL de teste (nunca use banco de produção):

```bash
DB_URL=jdbc:postgresql://localhost:5433/rede_apoio_test \
DB_USERNAME=rede_apoio_app \
DB_PASSWORD=SUA_SENHA_DE_TESTE \
JWT_SECRET="$(openssl rand -base64 32)" \
mvn clean verify
```

Os testes cobrem:
- `AuthAndSecurityIntegrationTest`: recuperação de senha (resposta idêntica para e-mails desconhecidos e cadastrados, geração/envio de link, armazenamento apenas do hash SHA-256, redefinição, bloqueio de reuso e token expirado, rate limit `429`), troca de senha autenticada, renovação de sessão (`/auth/refresh`) e permissões por perfil (`401`/`403`/`200`).
- `RodaConversaIntegrationTest`: listagem de rodas, bloqueio de PII no servidor, publicação, apoio, denúncia, detecção automática de risco (`PERIGO_AGORA`/`RISCO_VIDA`), moderação e escala de turnos.

## 4. Rotas da API (`/api/v1`)

### Autenticação e conta
- `POST /api/v1/auth/cadastro` — cadastra usuária (`USER`)
- `POST /api/v1/auth/cadastro-voluntaria` — cadastra conta (`VOLUNTARIA`) + perfil `EM_ANALISE`
- `POST /api/v1/auth/login` — autenticação JWT
- `GET /api/v1/auth/me` *(autenticada)* — perfil da usuária logada
- `PATCH /api/v1/auth/me` *(autenticada)* — atualiza `cidadeUf`
- `POST /api/v1/auth/refresh` *(autenticada)* — emite novo JWT
- `POST /api/v1/auth/alterar-senha` *(autenticada)* — troca senha validando a atual
- `POST /api/v1/auth/recuperar-senha` — solicita link de uso único por e-mail (com rate limit)
- `POST /api/v1/auth/redefinir-senha` — redefine senha validando token único e não expirado

### Unidades de apoio e tipos de serviço
- `GET /api/v1/unidades`, `GET /api/v1/unidades/{id}`
- `POST /api/v1/unidades`, `PUT /api/v1/unidades/{id}`, `DELETE /api/v1/unidades/{id}`, `POST /api/v1/unidades/{id}/verificacao` *(ADMIN)*
- `GET /api/v1/tipos-servico`, `GET /api/v1/tipos-servico/{id}`
- `POST/PUT/DELETE /api/v1/tipos-servico` *(ADMIN)*

### Profissionais voluntárias
- `GET /api/v1/profissionais`, `GET /api/v1/profissionais/{id}` (somente ativas e verificadas)
- `GET /api/v1/profissionais/me`, `POST/PUT/DELETE /api/v1/profissionais/me`, `PATCH /api/v1/profissionais/me/disponibilidade` *(autenticada)*
- `GET /api/v1/profissionais/pendentes` *(ADMIN)*
- `POST /api/v1/profissionais/{id}/verificacao` *(ADMIN)*

### Meu Apoio (favoritos)
- `GET /api/v1/meu-apoio`, `POST /api/v1/meu-apoio`, `DELETE /api/v1/meu-apoio/{id}` *(autenticada)*

### Roda de Conversa e Moderação
- `GET /api/v1/rodas` — lista as 4 rodas temáticas e mensagens ativas
- `POST /api/v1/rodas/{slug}/mensagens` — publica mensagem anônima (anti-PII + detecção `190`/`188`)
- `POST /api/v1/rodas/mensagens/{id}/apoiar` — reage com apoio
- `POST /api/v1/rodas/mensagens/{id}/denunciar` — envia mensagem para fila de moderação
- `GET /api/v1/rodas/moderacao` *(VOLUNTARIA / ADMIN)* — alertas de risco, denúncias e turnos
- `POST /api/v1/rodas/moderacao/denuncias/{id}/decisao` *(VOLUNTARIA / ADMIN)* — `REMOVER`, `BLOQUEAR` ou `MANTER`
- `POST /api/v1/rodas/moderacao/alertas/{mensagemId}/acompanhado` *(VOLUNTARIA / ADMIN)*
- `DELETE /api/v1/rodas/moderacao/mensagens/{mensagemId}` *(VOLUNTARIA / ADMIN)*
- `POST /api/v1/rodas/{slug}/moderacao/responder` *(VOLUNTARIA / ADMIN)*
- `POST /api/v1/rodas/moderacao/turnos/{turnoId}/alternar` *(VOLUNTARIA / ADMIN)*

## 5. Promover uma conta a ADMIN (ambiente local)

```sql
UPDATE usuaria SET role = 'ADMIN' WHERE email = 'seu-email@example.com';
```
