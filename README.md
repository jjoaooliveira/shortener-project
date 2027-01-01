# Encurtador de URLs

Encurtador de URLs com contas de usuário: uma API REST em Java e Spring Boot, um painel em React e login pelo Keycloak. O projeto roda localmente com um comando; não há uma instância pública.

## Funcionalidades

- Cadastro com verificação de e-mail, recuperação de senha e login (OAuth2/OIDC com PKCE).
- Links curtos com código gerado ou alias escolhido na criação.
- Título, data de expiração e busca por título, código ou destino.
- Troca do destino sem mudar o link curto.
- QR code para baixar e montador de parâmetros UTM.
- Estatísticas por link: cliques por dia, origens, navegadores e dispositivos, com bots fora dos totais por padrão.
- Bloqueio de destinos: o próprio domínio e uma lista configurável.
- Sem guardar o IP, o User-Agent ou a URL completa do `Referer` dos cliques, que são apagados após um prazo (400 dias por padrão).

## Capturas de tela

| Painel | Estatísticas |
|---|---|
| ![Painel com a lista de links](docs/imagens/painel.png) | ![Estatísticas de um link](docs/imagens/estatisticas.png) |
| **QR code** | **Tela de celular** |
| ![QR code de um link](docs/imagens/qr-code.png) | <img src="docs/imagens/painel-celular.png" alt="Painel em um celular" width="260"> |

## Arquitetura

```mermaid
flowchart LR
    B[Navegador] -->|"/app, /api e /{código}"| N[nginx]
    N -->|arquivos estáticos| R[React]
    N -->|"/api e /{código}"| A[API Spring Boot]
    A --> P[(PostgreSQL)]
    A --> C[(Redis)]
    B -->|login| K[Keycloak]
    A -->|chaves públicas dos tokens| K
```

O React não é um serviço à parte: são arquivos estáticos servidos pelo nginx e executados no navegador.

Principais decisões:

- **Mesma origem:** o nginx serve o React em `/app/` e encaminha o resto à API, sem CORS. A API fica em `/api` e o redirecionamento, em `/{código}`.
- **Login:** Authorization Code com PKCE na página do Keycloak. O React nunca recebe a senha e mantém os tokens só em memória. A API e o React usam apenas OIDC padrão.
- **Redirecionamento:** responde 302, pois um 301 ficaria no cache do navegador e esconderia cliques e trocas de destino. Link inexistente responde 404, e expirado, 410.
- **Cliques:** gravados fora da requisição, com fila limitada. Sob carga ou em uma falha, alguns podem ser perdidos, mas o redirecionamento não atrasa.
- **Códigos:** o código de um link excluído nunca é reutilizado.
- **Proteções:** limite de requisições por IP (50 por minuto por padrão) e cabeçalhos de segurança, inclusive CSP, no nginx.

## Tecnologias

- **API:** Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, HATEOAS, Actuator), Flyway, Bucket4j.
- **Dados:** PostgreSQL 17 e Redis 7 (cache).
- **Autenticação:** Keycloak.
- **Frontend:** React 19, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS.
- **Testes:** JUnit 5, Mockito, Testcontainers, Vitest, Testing Library, Playwright.

## Como rodar

É preciso ter o Docker com o Compose.

```bash
docker compose up -d --build
```

| Serviço | Endereço |
|---|---|
| Aplicação | http://localhost:8080 |
| Mailpit (e-mails enviados pelo Keycloak) | http://localhost:8025 |
| Keycloak (console: `admin` / `admin`) | http://localhost:8180/admin |
| PostgreSQL | `localhost:5432` |
| Redis | `localhost:6379` |

As portas só atendem na própria máquina, e as credenciais são de desenvolvimento.

Primeiro cadastro:

1. Abra http://localhost:8080, clique em **Entrar** e depois em **Register** (as páginas do Keycloak estão em inglês).
2. Preencha os dados e envie.
3. Abra o Mailpit em http://localhost:8025 e clique no link de verificação do e-mail recebido, no mesmo navegador.
4. Defina a senha, com pelo menos 12 caracteres. Você entra no painel.

Para parar, use `docker compose down`. Com `-v`, os dados e os usuários são apagados.

Variáveis opcionais podem ir em um arquivo `.env`; veja o [.env.example](.env.example).

## Desenvolvimento e testes

Requisitos: JDK 21, Node 24 e Docker. No Windows, use `.\mvnw.cmd` no lugar de `./mvnw`.

### API

A API usa a porta 8080, a mesma do nginx do Compose. Pare a aplicação completa e suba só as dependências:

```bash
docker compose stop frontend api
docker compose up -d postgres redis keycloak mailpit
export JWT_ISSUER_URI=http://localhost:8180/realms/shortener   # PowerShell: $env:JWT_ISSUER_URI = "..."
./mvnw spring-boot:run
```

Com o perfil `dev` (`./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"`), o contrato OpenAPI fica em `/v3/api-docs`.

```bash
./mvnw test                                                          # todos; requer Docker
./mvnw test "-Dtest=!*IntegrationTest*,!ShortenerApplicationTests"   # só unitários
```

### Frontend

Em `frontend/`, com a API em execução na porta 8080:

```bash
npm ci
npm run dev        # http://localhost:5173/app/
npm run lint
npm test
npm run build
```

O teste de ponta a ponta (`npm run test:e2e`) exige a aplicação inteira no Compose e, na primeira vez, `npx playwright install chromium`.

A imagem do nginx é conferida por `bash frontend/nginx/testar.sh <imagem>`, depois de `docker build -t <imagem> frontend`.

Em pull requests e no `master`, o CI roda os testes da API, os da imagem do nginx e o lint, os testes e o build do frontend.

## Produção

O `compose.yaml` é para uso local: roda o Keycloak em modo de desenvolvimento e não usa o perfil de produção. Para publicar:

- **API:** ative `SPRING_PROFILES_ACTIVE=prod`, que usa logs em JSON e não tem credenciais padrão. São obrigatórias `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_DATA_REDIS_HOST`, `JWT_ISSUER_URI` e `SHORTENER_BASEURL`; as duas últimas precisam usar `https`. Não exponha a API diretamente: ela confia nos cabeçalhos `X-Forwarded-*` de redes privadas.
- **nginx** (imagem de `frontend/`): defina `PUBLIC_URL`, o único host aceito, igual a `SHORTENER_BASEURL`, e `TRUSTED_PROXIES`. O TLS termina em um proxy à frente, que fala HTTP com o nginx. A configuração alcança a API pelo nome `api`, porta 8080, com o DNS interno do Docker.
- **Provedor de login:** o endereço é gravado na imagem do frontend pelo argumento de build `VITE_OIDC_AUTHORITY`. O realm em `keycloak/shortener-realm.json` só aceita endereços `localhost` e envia e-mails ao Mailpit; ajuste-o para o ambiente.

Os detalhes de cada variável estão no [.env.example](.env.example).

## Estrutura

```
src/                  API (Spring Boot), organizada por funcionalidade
  main/java/.../      resource, customer, click, security, infrastructure, shared
  main/resources/     configuração e migrações Flyway
  test/               testes unitários e de integração
frontend/             React
  src/                api, auth, components, layout, features
  e2e/                Playwright
  nginx/              configuração do proxy e páginas de erro
keycloak/             realm importado pelo Compose
docs/imagens/         capturas de tela
compose.yaml          ambiente local completo
```

## Roadmap

As fases concluídas, as decisões de arquitetura e o plano de autenticação própria com 2FA estão no [ROADMAP.md](ROADMAP.md).
