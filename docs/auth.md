# Módulo `auth`

Responsável por contas, autenticação, papéis e aprovação de organizadores.
Pacote: `dev.obrenoxs.ticketing.auth`. Contrato público em `auth.api`; todo o resto é `auth.internal`.

## Visão geral

| Peça | Decisão |
|---|---|
| Papéis | `BUYER`, `ORGANIZER`, `ADMIN`; **um papel por conta**, imutável |
| Access token | JWT HS256, 15 min, claims `sub`, `role`, `iat`, `exp`; tolerância de relógio de 60 s |
| Refresh token | opaco, 15 dias, só o **hash** (SHA-256) vai ao banco, rotação a cada uso |
| Senha | BCrypt (custo 10; 4 nos testes) |
| CPF | cifrado com AES-GCM (`cpf_encrypted`) + índice cego HMAC (`cpf_hmac`) para busca e unicidade |
| Sessão | stateless; sem cookie, sem CSRF |
| Tokens | Refresh e Verificação de e-mail são apagados 7 dias depois de expirar, por job horário |

## Fluxos

### Cadastro e verificação de e-mail
```
POST /auth/signup ──► 202 (resposta sempre genérica)
   ├─ e-mail/CPF novos ─► conta PENDING_EMAIL + token de verificação (+ perfil PENDING se ORGANIZER)
   └─ e-mail/CPF já existem ─► nada é criado (não revela que a conta existe)
GET /auth/verify-email?token=... ──► conta ACTIVE (UPDATE condicional: só o primeiro uso vale)
```
- `accountType` aceita só `BUYER` (padrão) ou `ORGANIZER`. **O cadastro nunca cria ADMIN** (enum próprio + guarda no domínio).
- `ORGANIZER` exige `organizerName`; `BUYER` não pode enviá-lo.
- Conta e perfil de organizador são gravados na **mesma transação**.

### Login, renovação e logout
```
POST /auth/login   ──► accessToken + refreshToken
POST /auth/refresh ──► par novo; o refresh antigo é consumido (rotação)
POST /auth/logout  ──► revoga a sessão; sempre 204 (não revela se o token existia)
```
- **Reuso de refresh já usado = suspeita de roubo**: a **família inteira** é revogada (e a revogação persiste mesmo com a exceção, via `noRollbackFor`).
- Renovar confere se a conta continua ativa.
- Falhas de login respondem sempre `INVALID_CREDENTIALS` (401), com o tempo de resposta equalizado para não vazar se o e-mail existe.

## Organizadores

- Pedido nasce `PENDING`. O `ADMIN` aprova ou rejeita em `/admin/organizers/**`.
- Aprovar/rejeitar é um `UPDATE ... WHERE status = 'PENDING'`: dois admins simultâneos não se sobrescrevem; quem perde recebe **409** (`ORGANIZER_ALREADY_DECIDED`); id inexistente dá **404**.
- O banco exige `decided_by` e `decided_at` quando o status deixa de ser `PENDING`.
- **O token diz o papel; o banco diz se o organizador está aprovado.** A aprovação é sempre lida do banco a cada operação (`OrganizerApprovals`), porque pode mudar depois da emissão do token.

## Criação do ADMIN

Só por carga controlada, nunca pela API (`AdminBootstrapService`):

- roda se as 4 variáveis existirem: `APP_BOOTSTRAP_ADMIN_EMAIL`, `_NAME`, `_PASSWORD`, `_CPF`;
- senha com no mínimo 12 caracteres (e até 72 bytes); senha fraca **impede a aplicação de subir**;
- idempotente; **nunca promove nem altera** uma conta existente;
- a conta nasce `ACTIVE`.

Dados de teste locais: `DevDataSeeder` (`APP_SEED_ENABLED=true` + `APP_SEED_PASSWORD`). **Desligado por padrão e nunca ligado na AWS.**

## Mapa de acesso às rotas

Padrão: tudo negado (`denyAll`); cada liberação é explícita. O teste `RouteAccessMatrixIntegrationTest` trava este mapa.

| Rota | Anônimo | BUYER | ORGANIZER | ADMIN |
|---|---|---|---|---|
| `POST /auth/signup`, `/login`, `/refresh`, `/logout` | ok | ok | ok | ok |
| `GET /auth/verify-email` | ok | ok | ok | ok |
| `GET /auth/me` | 401 | ok | ok | ok |
| `/admin/**` | 401 | 403 | 403 | ok |
| qualquer outra rota | 401 | 403 | 403 | 403 |

Defesa em duas camadas: regra de URL (`/admin/**`) + `@PreAuthorize("hasRole('ADMIN')")` no controller (`@EnableMethodSecurity`).
Nas rotas públicas de `/auth`, um header `Authorization` é ignorado (senão um token vencido bloquearia o login).

Actuator em porta separada (8081): públicos apenas `health`, `info` e `prometheus`.

## Limite de tentativas (token bucket)

| Política | Chave | Padrão |
|---|---|---|
| `LOGIN` | IP | 10 / min |
| `LOGIN_FAILURE` | conta/IP | 5 / min |
| `SIGNUP` | IP | 5 / hora |

Estouro responde **429** com `Retry-After`. O 429 sai antes de qualquer verificação de senha. Desligado nos testes comuns (`app.rate-limit.enabled=false`) e provado em `RateLimitIntegrationTest`.

## API pública (`auth.api`)

- `CurrentAccountProvider.require()` → `CurrentAccount(id, role)`, lido do token.
- `OrganizerApprovals.isApproved(id)` / `requireApproved(id)` → sempre do banco; recusa com 403 `ORGANIZER_NOT_APPROVED`.

Outros módulos dependem **só** destes tipos, nunca de `auth.internal` (regra verificada pelo `ArchitectureTest`).

## Testes

- Unitários (rodam sem Docker): serviços, validações, conversor de token, fachada.
- Integração (Testcontainers/Postgres): consultas condicionais, jornada completa (`AuthJourneyIntegrationTest`), admin, matriz de rotas, 429, bootstrap e seeder.
- Dados de apoio: `AuthTestData`.

## Pendências conhecidas

| Item | Quando tratar |
|---|---|
| `LoggingEmailVerificationNotifier` escreve o link secreto no log | trocar por envio real antes de ir para a AWS (fase de notificações) |
| Avisar por e-mail o dono quando alguém tenta cadastrar e-mail já existente | fase de notificações |
| `X-Forwarded-For` / IP real atrás do balanceador (limite por IP) | deploy na AWS |
| Refresh compartilha o bucket do `LOGIN` | separar se a medição pedir |
| Reuso estrito derruba duas renovações simultâneas legítimas | avaliar janela de tolerância |
| Refresh token no corpo JSON | endurecer com cookie `HttpOnly` |
| Corpos de 401/403 vêm vazios do Spring | padronizar em JSON, se necessário |
| Porta 8081 (Actuator/prometheus) não pode ficar exposta à internet | regra de rede no deploy |
| Senha do ADMIN inicial vem de variável de ambiente | cofre de segredos na AWS |
| `Account.activate()` ficou redundante com o `UPDATE` atômico | limpeza |
