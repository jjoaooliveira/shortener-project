# CLAUDE.md

Encurtador de URLs: API REST (HAL/HATEOAS) em Java 21 e Spring Boot 4.1, com PostgreSQL, Flyway, Redis (cache) e autenticação por JWT (OAuth2 Resource Server).

O projeto Maven fica na raiz do repositório.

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

Para rodar a aplicação é preciso:

- `docker compose up -d` (`compose.yaml`), que sobe PostgreSQL (`localhost:5432`), Redis (`localhost:6379`), Keycloak (`localhost:8180`) e Mailpit, que recebe os e-mails do Keycloak (`localhost:8025`).
- Para usar outro banco, defina `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`. O padrão é o banco `shortener`, com usuário e senha `dev`.
- A variável de ambiente `JWT_ISSUER_URI` com o emissor dos tokens (`http://localhost:8180/realms/shortener` no Compose). Sem ela a aplicação não sobe. O `.env.example` lista todas as variáveis; o Compose lê o `.env`, a aplicação não.
- Opcional: `SHORTENER_BASEURL` (`shortener.base-url`), o endereço público dos links curtos. O padrão é `http://localhost:8080`; um valor inválido impede a aplicação de subir.

O contrato OpenAPI fica em `/v3/api-docs` (JSON) e `/v3/api-docs.yaml`, sem token e só no perfil `dev` (`application-dev.yaml`). Fora dele, `springdoc.api-docs.enabled` é `false`: a rota dá 401 sem token e 404 com token. Não há Swagger UI.

O CI (`.github/workflows/ci.yml`) roda `./mvnw test` em pull requests e no `master`, em um runner local (`shortener-local`). Se o repositório voltar a ser público, use `ubuntu-latest`: um PR de terceiros executaria código na máquina do runner.

## Arquitetura

O código em `com.jjoaooliveira.shortener` é organizado por funcionalidade e depois por camada:

- `resource/`: links encurtados. `customer/`: usuários. Cada um tem `controller/`, `usecase/` e `domain/`.
- `infrastructure/`: rate limit (Bucket4j, por IP, em memória; 50 req/min por padrão, configurável em `shortener.rate-limit.capacity` e `.period`), gerador de códigos (NanoId, 8 caracteres), cache (`CacheConfiguration`) e tradução de exceções em `ProblemDetail` (`ApiExceptionHandler`).
- `security/`: cadeia de filtros, conversão do JWT em authorities e `SpringAuthenticatedUserService`, que fornece o username (claim `sub`) e os demais claims do token.
- `shared/`: `InvalidValueException`, lançada pelos value objects.

Fluxo: controller → caso de uso (`execute`) → repositório. O controller converte o DTO em `EntityModel` com um `*ModelAssembler`; nas listas, passe-o ao `PagedResourcesAssembler`, para cada item ter seus links.

O link curto completo é a relação HAL `short`, criada no `ResourceModelAssembler` a partir de `shortener.base-url`. Não o monte com o Host da requisição nem o inclua no `ResourceDTO`, que vai para o cache.

A API fica em `/api`: `/api/customers/me`, `/api/customers/{username}`, `/api/customers/me/resources`, `/api/resources` e `/api/resources/{id}`. O prefixo está no `@RequestMapping` de cada controller; não use um prefixo global, que alcançaria o redirecionamento.

Só `GET` e `HEAD /{code}`, na raiz, são públicos: é o redirecionamento (302). No perfil `dev`, o contrato OpenAPI também é. As demais rotas exigem JWT, inclusive caminhos inexistentes em `/api/`. `GET /api` casa com `/{code}` e responde 404, pois nenhum código gerado tem esse valor.

A API não usa sessão, e o CSRF está desativado. Isso só é seguro enquanto a única credencial for o cabeçalho `Authorization`; não autentique por cookie.

O token precisa ter o emissor de `JWT_ISSUER_URI` e a audiência de `JWT_AUDIENCE` (padrão `shortener-api`). Com `JWT_AUDIENCE` vazia a aplicação não sobe (`RequiredJwtAudience`), pois o Spring deixaria de validar a audiência, sem aviso. Se a API não alcança o Keycloak pelo endereço do emissor, como dentro do Compose, defina também `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI`.

O realm fica em `keycloak/shortener-realm.json` e só é importado quando ainda não existe: para aplicar mudanças do arquivo, apague o volume `keycloak-data`, o que remove os usuários. Declarar `clientScopes` impede o Keycloak de criar os escopos embutidos; por isso o arquivo os declara, inclusive `basic`, que fornece o `sub`. A API usa só OIDC padrão, sem bibliotecas do Keycloak.

Atrás do proxy, o IP do cliente (rate limit), o esquema, o host e a porta (links HAL) vêm dos cabeçalhos `X-Forwarded-*` (`server.forward-headers-strategy: native`). O proxy deve enviar `X-Forwarded-Proto`, `-Host` e `-Port` (a porta dentro de `-Host` é ignorada) e sobrescrever `X-Forwarded-For` com o IP da conexão, sem repassar o valor recebido.

O Tomcat aceita esses cabeçalhos de qualquer IP privado ou de loopback: não exponha a API diretamente em rede interna não confiável, pois um cliente falsificaria o próprio IP e burlaria o rate limit.

## Convenções

- **Casos de uso:** uma classe `@Component` por operação, com um método `execute`, estendendo `ResourceUseCase` ou `CustomerUseCase`. Ficam em `usecase/user/` ou `usecase/admin/`. A entrada é um record `*Request`; a saída é um DTO, nunca a entidade.
- **Posse:** casos de uso do usuário obtêm o username de `SpringAuthenticatedUserService`, nunca da requisição, e o incluem na consulta (`findByIdAndUsername`). `GetResourceByCode` é a exceção, por ser público.
- **Domínio:** value objects são records package-private que validam no construtor (`Code`, `Address`, `Name`, `Email`). Regras novas de `Address`, `Name` e `Email` ficam no método `of`, não no construtor: o Hibernate usa o construtor ao carregar registros, e os antigos deixariam de abrir. Os construtores das entidades também são package-private: crie instâncias por `ResourceFactory` e `CustomerFactory`. Atenção à ordem: `CustomerFactory.create(username, email, name)`.
- **Repositórios:** interfaces `JpaRepository` com nome no plural (`Resources`, `Customers`), dentro de `domain/`.
- **Criação de links:** `CreateResource` repete a gravação quando o código colide. Não o torne transacional nem o chame dentro de outra transação: a violação aborta a transação no PostgreSQL.
- **Criação de clientes:** o cliente nasce no primeiro `GET` ou `PATCH /api/customers/me`, em `AuthenticatedCustomerUseCase`, com nome e e-mail do token; sem o claim `email`, a resposta é 400. Um cliente existente nunca é sobrescrito com dados do token. O e-mail pode se repetir: quem identifica é o `sub`. Uma coluna nova em `Customer` precisa entrar também no SQL de `Customers.insertIfAbsent`.
- **Exclusão de clientes:** `DeleteCustomerByUsername` apaga também os links, mesmo sem linha em `customers`, pois é possível criar links sem ter acessado `/api/customers/me`. Por isso `customer` depende de `resource`; não crie a dependência inversa.
- **Ordenação:** `GetAllResources` aceita só os campos de uma lista. Inclua nela os campos novos que devam ser ordenáveis.
- **Injeção:** por construtor. O projeto não usa Lombok.
- **Autorização:** `@PreAuthorize` no caso de uso, com authorities `resource:create`, `resource:read`, `resource:read:list`, `resource:update` e `resource:delete`, `hasRole('USER')` ou `hasRole('ADMIN')`. As authorities `resource:*` vêm do claim `scope` (ou `scp`); os papéis vêm só do claim `roles`, no nível raiz do token.
- **Erros:** valor inválido lança `InvalidValueException` (400) e recurso ausente lança `*NotFoundException` (404). Se todas as tentativas de gerar um código colidirem, `ShortCodeUnavailableException` (503). Não crie um handler genérico de `Exception`: ele engoliria os 403 do Spring Security.
- **Contrato OpenAPI:** `OpenApiConfiguration` completa o que o springdoc não infere (status, erros, segurança e campos obrigatórios). Ao criar ou alterar um endpoint, atualize-a junto com `OpenApiIntegrationTest`. `MessageConverterConfiguration` remove o conversor YAML que o springdoc traria para todas as rotas.
- **Cache:** a chave de dados do usuário deve incluir o username, pois um acerto no cache não passa pelo filtro da consulta. Toda escrita em links precisa chamar `ResourcePageCache.evict(username)`, que apaga só as páginas daquele usuário em `resource:page`. Cada cache tem serializador próprio em `CacheConfiguration`.
- **Banco:** o Hibernate só valida o schema (`ddl-auto: validate`). Toda mudança em entidade exige uma nova migração `V<n>__NOME.sql` em `src/main/resources/db/migration`; não edite as já aplicadas. Um trigger impede alterar `resources.created_at`.
- **Testes:** JUnit 5, Mockito e AssertJ, com nomes `should...` e blocos Arrange/Act/Assert. Controllers usam `MockMvcBuilders.standaloneSetup`; por isso, segurança, cache e serialização **não** são exercitados. Mudanças nessas áreas precisam de um teste `*IntegrationTest` com `@IntegrationTest`. O MockMvc também não passa pelo Tomcat: o que depende dele, como os cabeçalhos `X-Forwarded-*`, exige servidor real (`ForwardedHeadersIntegrationTest`).
- **Commits:** Conventional Commits em inglês (`feat:`, `fix:`, `refactor:`, `test:`).

## Problemas conhecidos

Remova cada item ao corrigi-lo.

- **Excluir o cliente não revoga o acesso:** enquanto a conta existir no Keycloak, a pessoa pode criar links e voltar a ser cliente em `/api/customers/me`. O token já emitido vale até expirar (5 minutos), mesmo com a conta desativada. Para excluir de vez: desative a conta e encerre as sessões no Keycloak, espere o token expirar e só então chame o `DELETE`, que pode ser repetido.
- **O contrato entre o realm e a API não tem teste automatizado:** os testes assinam os próprios tokens. Ao mudar `keycloak/shortener-realm.json`, confira com um login real.
