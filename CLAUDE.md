# CLAUDE.md

Encurtador de URLs: API REST (HAL/HATEOAS) em Java 21 e Spring Boot 4.1, com PostgreSQL, Flyway, Redis (cache) e autenticação por JWT (OAuth2 Resource Server). O frontend é em React e TypeScript.

O projeto Maven fica na raiz do repositório, e o frontend, em `frontend/`.

## Comandos

No Windows, use `.\mvnw.cmd` no lugar de `./mvnw`.

```bash
./mvnw test "-Dtest=!*IntegrationTest*,!ShortenerApplicationTests"   # só unitários, sem Docker
./mvnw test -Dtest=ResourceUseCasesTest           # uma classe
./mvnw test -Dtest=ResourceUseCasesTest#shouldUpdateResourceAddress
./mvnw test                                       # tudo; requer Docker
./mvnw spring-boot:run
./mvnw spring-boot:run "-Dspring-boot.run.profiles=dev"   # também publica o contrato OpenAPI
```

Os testes anotados com `@IntegrationTest` sobem o contexto completo com PostgreSQL e Redis via Testcontainers; só exigem o Docker em execução.

Frontend, em `frontend/` (Node 24):

```bash
npm ci
npm run dev        # http://localhost:5173/app/; encaminha /api para a 8080
npm run lint       # inclui a conferência dos tipos gerados do contrato
npm test           # Vitest
npm run build
npm run test:e2e   # Playwright; exige a aplicação inteira no Compose
```

Na primeira vez, o Playwright precisa de `npx playwright install chromium`. Cada execução cria uma conta `e2e-*@example.com` no Keycloak, que não é apagada.

`docker compose up -d --build` sobe tudo: a aplicação em `http://localhost:8080`, PostgreSQL (`localhost:5432`), Redis (`localhost:6379`), Keycloak (`localhost:8180`) e Mailpit, que recebe os e-mails do Keycloak (`localhost:8025`). Para reconstruir só a aplicação, use `docker compose up -d --build --no-deps api frontend`; sem `--no-deps`, o Compose pode recriar o Keycloak.

Para rodar a API fora do Compose é preciso:

- Subir só as dependências, pois a API também usa a 8080: `docker compose up -d postgres redis keycloak mailpit`.
- Para usar outro banco, defina `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`. O padrão é o banco `shortener`, com usuário e senha `dev`.
- A variável de ambiente `JWT_ISSUER_URI` com o emissor dos tokens (`http://localhost:8180/realms/shortener` no Compose). Sem ela a aplicação não sobe. O `.env.example` lista todas as variáveis; o Compose lê o `.env`, a aplicação não.
- Opcional: `SHORTENER_BASEURL` (`shortener.base-url`), o endereço público dos links curtos. O padrão é `http://localhost:8080`; um valor inválido impede a aplicação de subir.
- Opcional: `SHORTENER_DESTINATION_BLOCKEDDOMAINS` (`shortener.destination.blocked-domains`), domínios recusados como destino, separados por vírgula e com os subdomínios. Vazia por padrão; um valor que não seja só o domínio impede a aplicação de subir.
- Opcional: `SHORTENER_CLICKS_RETENTION` (`shortener.clicks.retention`), por quanto tempo os cliques ficam guardados. O padrão é `400d`; um valor sem unidade ou menor que um dia impede a aplicação de subir.

O perfil de produção é ativado com `SPRING_PROFILES_ACTIVE=prod`: log em JSON (ECS) e nenhuma credencial padrão. Exige, sem valor vazio, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_DATA_REDIS_HOST`, `JWT_ISSUER_URI` e `SHORTENER_BASEURL`, as duas últimas com https; recusa também o contrato OpenAPI ligado, mesmo com `prod,dev`. O Compose não o usa. Uma variável obrigatória nova entra em `application-prod.yaml`, sem padrão, e em `RequiredProductionSettings`.

O contrato OpenAPI fica em `/v3/api-docs` (JSON) e `/v3/api-docs.yaml`, sem token e só no perfil `dev` (`application-dev.yaml`). Fora dele, `springdoc.api-docs.enabled` é `false`: a rota dá 401 sem token e 404 com token. Não há Swagger UI.

O CI (`.github/workflows/ci.yml`) roda `./mvnw test`, o teste da imagem do nginx e, no frontend, lint, testes e build, em pull requests e no `master`, em runners do GitHub (`ubuntu-latest`). O Playwright fica fora do CI, pois exige a aplicação inteira no Compose.

## Arquitetura

O código em `com.jjoaooliveira.shortener` é organizado por funcionalidade e depois por camada:

- `resource/`: links encurtados. `customer/`: usuários. Cada um tem `controller/`, `usecase/` e `domain/`.
- `click/`: registro dos cliques e estatísticas. Depende de `resource`, nunca o inverso: a ligação é o evento `ResourceAccessed`, publicado pelo redirecionamento.
- `infrastructure/`: rate limit (Bucket4j, por IP, em memória; 50 req/min por padrão, configurável em `shortener.rate-limit.capacity` e `.period`), gerador de códigos (NanoId, 8 caracteres), cache (`CacheConfiguration`) e tradução de exceções em `ProblemDetail` (`ApiExceptionHandler`).
- `security/`: cadeia de filtros, conversão do JWT em authorities e `SpringAuthenticatedUserService`, que fornece o username (claim `sub`) e os demais claims do token.
- `shared/`: `InvalidValueException`, lançada pelos value objects.

Fluxo: controller → caso de uso (`execute`) → repositório. O controller converte o DTO em `EntityModel` com um `*ModelAssembler`; nas listas, passe-o ao `PagedResourcesAssembler`, para cada item ter seus links.

O link curto completo é a relação HAL `short`, criada no `ResourceModelAssembler` a partir de `shortener.base-url`. Não o monte com o Host da requisição nem o inclua no `ResourceDTO`, que vai para o cache.

A API fica em `/api`: `/api/customers/me`, `/api/customers/{username}`, `/api/customers/me/resources`, `/api/resources`, `/api/resources/{id}` e `/api/resources/{id}/statistics`. O prefixo está no `@RequestMapping` de cada controller; não use um prefixo global, que alcançaria o redirecionamento.

Só `GET` e `HEAD /{code}`, na raiz, são públicos: é o redirecionamento (302; 404 se não existe ou o destino não é permitido; 410 se expirou). No perfil `dev`, o contrato OpenAPI também é. Também são públicos `/actuator/health` e `/actuator/health/readiness`, que só informam o status; o Actuator não expõe mais nada. As demais rotas exigem JWT, inclusive caminhos inexistentes em `/api/`. `GET /api` e `GET /actuator` casam com `/{code}` e respondem 404, pois nenhum código gerado tem esses valores e os aliases são reservados.

O healthcheck do Compose usa a readiness, que não consulta banco nem Redis: com `/actuator/health`, uma queda do Redis deixaria a API "unhealthy".

A API não usa sessão, e o CSRF está desativado. Isso só é seguro enquanto a única credencial for o cabeçalho `Authorization`; não autentique por cookie.

O token precisa ter o emissor de `JWT_ISSUER_URI` e a audiência de `JWT_AUDIENCE` (padrão `shortener-api`). Com `JWT_AUDIENCE` vazia a aplicação não sobe (`RequiredJwtAudience`), pois o Spring deixaria de validar a audiência, sem aviso. Se a API não alcança o Keycloak pelo endereço do emissor, como dentro do Compose, defina também `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI`.

O realm fica em `keycloak/shortener-realm.json` e só é importado quando ainda não existe: para aplicar mudanças do arquivo, apague o volume `keycloak-data`, o que remove os usuários. Declarar `clientScopes` impede o Keycloak de criar os escopos embutidos; por isso o arquivo os declara, inclusive `basic`, que fornece o `sub`. A API usa só OIDC padrão, sem bibliotecas do Keycloak.

Atrás do nginx, o IP do cliente (rate limit), o esquema, o host e a porta (links HAL) vêm dos cabeçalhos `X-Forwarded-*` (`server.forward-headers-strategy: native`). O nginx, ou outro proxy direto à frente da API, deve enviar `X-Forwarded-Proto`, `-Host` e `-Port` (a porta dentro de `-Host` é ignorada) e sobrescrever `X-Forwarded-For` com o IP da conexão, sem repassar o valor recebido.

O Tomcat aceita esses cabeçalhos de qualquer IP privado ou de loopback: não exponha a API diretamente em rede interna não confiável, pois um cliente falsificaria o próprio IP e burlaria o rate limit.

O nginx de `frontend/nginx/` serve o React em `/app/` e encaminha o resto à API. No Compose, a API não publica porta, e o `compose.yaml` fixa os endereços dela, sem ler os do `.env`. Um 404 da API em caminho de um só segmento vira `errors/link-nao-encontrado.html`, e um 410, `errors/link-expirado.html`, com o mesmo status; os de `/api/` passam intactos. No nginx, um `add_header` em um `location` anula os herdados: inclua ali `snippets/cabecalhos-seguranca.conf`.

A configuração do nginx é um template (`nginx/templates/`), preenchido na subida por `nginx/preparo/15-configuracao.envsh`, que impede o contêiner de subir com valor inválido:

- `PUBLIC_URL` (padrão `http://localhost:8080`): o único endereço aceito, igual a `SHORTENER_BASEURL`. Outro host, inclusive `127.0.0.1`, tem a conexão fechada (444). O esquema, o host e a porta enviados à API vêm dela, não da requisição.
- `TRUSTED_PROXIES`: IPs do proxy que termina o TLS à frente do nginx, obrigatória com https. Só deles se aceita o IP do visitante, que esse proxy precisa acrescentar a `X-Forwarded-For`.
- `VITE_OIDC_AUTHORITY` é argumento de build: vai no JavaScript e na CSP. Trocar o provedor exige reconstruir a imagem.

A CSP não permite script nem estilo embutidos, nem recursos de outra origem além do provedor; o que precisar disso exige mudar o template. O hash do `<style>` das páginas de `errors/` é calculado no build, e a tag não pode ter atributos.

O log de acesso padrão é `anonimo` (IP truncado, sem User-Agent nem `Referer`), para não ligar um visitante ao link acessado. Só `/api/` e `/app/` usam `sem_codigo`, com o IP inteiro. Os dois omitem o código de autorização do login e o termo da busca. Todo `server` novo precisa declarar o seu `access_log`, ou vale o da imagem, com tudo. Erros de requisição não são registrados, pois trariam o IP: investigue um 502 pelo status no log de acesso.

`frontend/nginx/testar.sh` confere na imagem pronta os hosts, os cabeçalhos, o log e a recusa de configuração inválida; o CI o executa. Ao mudar o nginx, atualize-o.

No Docker Desktop, todos os acessos chegam com o mesmo IP e dividem o rate limit. Para aumentá-lo no Compose, defina `SHORTENER_RATELIMIT_CAPACITY`.

### Frontend

Em `frontend/src`: `api/` (cliente HTTP e erros), `auth/` (sessão), `components/` (componentes compartilhados), `layout/` e `features/` (telas).

O login é Authorization Code com PKCE, só com OIDC padrão. Os tokens ficam apenas em memória: não os grave em `localStorage` nem `sessionStorage`. Ao recarregar a página, a sessão volta pelo SSO do provedor em um iframe da própria origem (`silent-callback.html`); por isso `X-Frame-Options` é `SAMEORIGIN`, e não `DENY`.

## Convenções

- **Casos de uso:** uma classe `@Component` por operação, com um método `execute`, estendendo `ResourceUseCase` ou `CustomerUseCase`. Ficam em `usecase/user/` ou `usecase/admin/`; os que nenhum usuário aciona, `RecordClick` (recebe o evento) e `DeleteExpiredClicks` (agendado), ficam em `usecase/`. A entrada é um record `*Request`; a saída é um DTO, nunca a entidade.
- **Posse:** casos de uso do usuário obtêm o username de `SpringAuthenticatedUserService`, nunca da requisição, e o incluem na consulta (`findByIdAndUsername`). `GetResourceByCode` é a exceção, por ser público.
- **Domínio:** value objects são records package-private que validam no construtor (`Code`, `Address`, `Title`, `Expiration`, `Name`, `Email`). Regras novas ficam no método `of`, não no construtor: o Hibernate usa o construtor ao carregar registros, e os antigos deixariam de abrir. Os construtores das entidades também são package-private: crie instâncias por `ResourceFactory` e `CustomerFactory`. Atenção à ordem: `CustomerFactory.create(username, email, name)`.
- **Repositórios:** interfaces `JpaRepository` com nome no plural (`Resources`, `Customers`), dentro de `domain/`.
- **Criação de links:** `CreateResource` repete a gravação quando o código colide. Não o torne transacional nem o chame dentro de outra transação: a violação aborta a transação no PostgreSQL.
- **Alias:** é o próprio `code`, escolhido pelo usuário só na criação; não muda depois, e maiúsculas fazem diferença. As regras ficam em `Code.ofAlias`. Uma rota nova de um segmento, na API ou no nginx, precisa entrar na lista de palavras reservadas, que vale para qualquer grafia. Alias em uso dá 409 (`AliasAlreadyInUseException`), sem nova tentativa.
- **Códigos excluídos:** nunca são reutilizados, para outra pessoa não receber as visitas do link antigo. Triggers em `resources` os guardam em `retired_codes` e recusam a gravação com o erro de `resources_code_key`, tratado como colisão. Nos testes, não repita um código depois de apagá-lo.
- **Edição parcial:** em `UpdateResourceRequest`, `null` é campo ausente (não muda) e `Optional.empty()` é `null` no JSON (remove título ou expiração). Isso depende de `spring.jackson.deserialization.use-null-for-missing-reference-values`. Só os campos enviados são validados, para links antigos continuarem editáveis.
- **Destino permitido:** `DestinationPolicy` recusa o host de `shortener.base-url`, em qualquer porta, e os domínios bloqueados. Vale na criação, na troca do destino e no redirecionamento, então bloquear um domínio desativa os links que já existem. Eles saem da API com `blocked: true`, e o painel os marca como "Bloqueado".
- **Limite do destino:** os 2048 caracteres de `Address` contam a forma codificada, que vai no cabeçalho `Location`. O React repete os limites em `features/links/` (`address.ts`, `linkValues.ts` e `SearchForm.tsx`).
- **Criação de clientes:** o cliente nasce no primeiro `GET` ou `PATCH /api/customers/me`, em `AuthenticatedCustomerUseCase`, com nome e e-mail do token; sem o claim `email`, a resposta é 400. Um cliente existente nunca é sobrescrito com dados do token. O e-mail pode se repetir: quem identifica é o `sub`. Uma coluna nova em `Customer` precisa entrar também no SQL de `Customers.insertIfAbsent`.
- **Cliques:** só conta o `GET` que resultou em 302. `ClickListener` grava em outra thread, com fila limitada, e pode descartar cliques; nada ali pode atrasar ou quebrar o redirecionamento. O executor não é um bean, pois o Spring Boot deixaria de criar o `applicationTaskExecutor`. A aplicação nunca guarda nem registra em log o IP, o User-Agent ou a URL do `Referer`. Excluir o link apaga os cliques (`ON DELETE CASCADE`).
- **Retenção dos cliques:** `DeleteExpiredClicks` apaga os vencidos uma vez por dia, a partir de 10 minutos depois de a aplicação subir, em lotes com transação própria; não o torne transacional. Se aumentar o período máximo das estatísticas, confira se o prazo padrão ainda o cobre.
- **Classificação do visitante:** fica em `UserAgent`, e a ordem das verificações importa. Um valor novo em `Browser` ou `DeviceType` muda o contrato e precisa de nome em português no React.
- **Estatísticas:** os limites de cada dia são calculados em Java (`StatisticsPeriod`), por causa do horário de verão; não passe o fuso ao PostgreSQL. Bots ficam fora dos totais, salvo com `includeBots`. Não há cache.
- **Exclusão de clientes:** `DeleteCustomerByUsername` apaga também os links, mesmo sem linha em `customers`, pois é possível criar links sem ter acessado `/api/customers/me`. Por isso `customer` depende de `resource`; não crie a dependência inversa.
- **Ordenação:** `GetAllResources` aceita só os campos de uma lista. Inclua nela os campos novos que devam ser ordenáveis.
- **Injeção:** por construtor. O projeto não usa Lombok.
- **Autorização:** `@PreAuthorize` no caso de uso, com authorities `resource:create`, `resource:read`, `resource:read:list`, `resource:update` e `resource:delete`, `hasRole('USER')` ou `hasRole('ADMIN')`. As authorities `resource:*` vêm do claim `scope` (ou `scp`); os papéis vêm só do claim `roles`, no nível raiz do token.
- **Erros:** valor inválido lança `InvalidValueException` (400), com o nome do campo da requisição quando houver, que sai em `field` no `ProblemDetail` e diz ao formulário onde mostrar o erro (em `linkValues.ts`, no caso dos links); recurso ausente lança `*NotFoundException` (404). Se todas as tentativas de gerar um código colidirem, `ShortCodeUnavailableException` (503). Não crie um handler genérico de `Exception`: ele engoliria os 403 do Spring Security.
- **Contrato OpenAPI:** `OpenApiConfiguration` completa o que o springdoc não infere (status, erros, segurança e campos obrigatórios). Ao criar ou alterar um endpoint, atualize-a junto com `OpenApiIntegrationTest`. `MessageConverterConfiguration` remove o conversor YAML que o springdoc traria para todas as rotas.
- **Contrato no frontend:** os tipos do React vêm de `frontend/openapi.json`, e um teste falha se ele divergir da API. Ao mudar a API, rode `./mvnw test "-Dtest=OpenApiIntegrationTest#shouldMatchTheFrontendContract" "-Dopenapi.update=true"` e depois `npm run generate:api` em `frontend/`. Não edite `openapi.json` nem `src/api/schema.d.ts` à mão.
- **Chamadas à API no React:** use `unwrap(api.GET(...))`, que rejeita com `ApiError`, e mostre o erro com `ErrorNotice`. Para bloquear um botão que pode estar com o foco, use `loading` ou `aria-disabled`, pois `disabled` o descarta. Não siga os links HAL, que são absolutos; só `_links.short` é usado, para exibir e copiar.
- **Sessão no frontend:** renove só por `renewSession` (`auth/session.ts`): se o provedor recusar, ela encerra a sessão local; em falha de rede, timeout ou 5xx, a mantém. Não religue o `automaticSilentRenew` da biblioteca, que ignora essa regra. "Sair" encerra também as outras abas da mesma pessoa (`auth/logoutChannel.ts`).
- **Mensagens de erro no frontend:** `ApiError.message` é sempre em português e pode ir para a tela; `detail` é o texto da API e não deve ser exibido.
- **Idioma do frontend:** código em inglês, interface em português.
- **Cache:** a chave de dados do usuário deve incluir o username, pois um acerto no cache não passa pelo filtro da consulta. Toda escrita em links precisa chamar `ResourcePageCache.evict(username)`, que apaga só as páginas daquele usuário em `resource:page`, inclusive as de buscas. A chave inclui o termo buscado. Cada cache tem serializador próprio em `CacheConfiguration`.
- **Banco:** o Hibernate só valida o schema (`ddl-auto: validate`). Toda mudança em entidade exige uma nova migração `V<n>__NOME.sql` em `src/main/resources/db/migration`; não edite as já aplicadas. Um trigger impede alterar `resources.created_at`.
- **Testes:** JUnit 5, Mockito e AssertJ, com nomes `should...` e blocos Arrange/Act/Assert. Controllers usam `MockMvcBuilders.standaloneSetup`; por isso, segurança, cache e serialização **não** são exercitados. Mudanças nessas áreas precisam de um teste `*IntegrationTest` com `@IntegrationTest`. O MockMvc também não passa pelo Tomcat: o que depende dele, como os cabeçalhos `X-Forwarded-*`, exige servidor real (`ForwardedHeadersIntegrationTest`). No frontend, use `renderWithProviders` e `stubApi`, de `src/test/`.
- **Commits:** Conventional Commits em inglês (`feat:`, `fix:`, `refactor:`, `test:`).

## Problemas conhecidos

Remova cada item ao corrigi-lo.

- **Excluir o cliente não revoga o acesso:** enquanto a conta existir no Keycloak, a pessoa pode criar links e voltar a ser cliente em `/api/customers/me`. O token já emitido vale até expirar (5 minutos), mesmo com a conta desativada. Para excluir de vez: desative a conta e encerre as sessões no Keycloak, espere o token expirar e só então chame o `DELETE`, que pode ser repetido.
- **O contrato entre o realm e a API não é testado no CI:** os testes Java assinam os próprios tokens. Ao mudar `keycloak/shortener-realm.json`, recrie o realm e rode `npm run test:e2e`, que faz cadastro e login reais.
- **O rate limit conta cada IPv6 em separado:** quem tem uma rede /64 troca de endereço e burla o limite. Ao hospedar com IPv6, use o prefixo /64 como chave em `Bucket4jRateLimitFilter`.
- **A lista pode não mostrar um link recém-criado:** acontece se ele for criado antes de a primeira listagem terminar, e some ao recarregar. A causa provável é o TanStack Query reaproveitar a busca em andamento ao invalidar. Pode deixar o Playwright instável.
