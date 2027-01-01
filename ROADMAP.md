# Roadmap do encurtador de URLs

## Objetivo

Um encurtador de URLs com autenticação de usuário e frontend em React.

A API já faz CRUD de links por usuário, redireciona e valida JWT. Faltam:

- quem emita o token (não há cadastro nem login);
- o frontend;
- um ambiente que suba com um comando;
- os recursos comuns em outros encurtadores.

O projeto roda localmente e fica pronto para publicar. A autenticação usa o **Keycloak**; um mecanismo interno, com hash no banco e 2FA, é plano futuro.

## Decisões de arquitetura

| Tema | Decisão | Motivo |
|---|---|---|
| Rotas | Redirecionamento em `/{code}`, API em `/api/**`, React em `/app/**` | Antes, a API e os códigos dividiam a raiz; as telas do React colidiriam com `/{code}` |
| Origem | Um proxy nginx serve o React e encaminha o resto à API | Mesma origem, sem CORS |
| Login | Authorization Code com PKCE, pela página do Keycloak | O React nunca recebe a senha |
| Identidade | `username` do cliente = claim `sub` (UUID do Keycloak) | Não muda nem é reaproveitado |
| Redirecionamento | Continua 302 | O 301 fica no cache do navegador e esconde cliques e trocas de destino |
| Cliques | Evento em memória, gravado por listener assíncrono com fila limitada | Não atrasa o redirecionamento e dispensa o RabbitMQ; perder alguns cliques em uma queda é aceitável |
| Frontend | `frontend/`: Vite, React, TypeScript, React Router, TanStack Query, Tailwind, `react-oidc-context` | |

## Fases

### Fase 1: Base e correções

- [x] Remover de `pom.xml` as dependências sem uso: `spring-boot-starter-amqp`, seu módulo de teste e `h2`.
- [x] Criar `compose.yaml` com PostgreSQL e Redis, e ler URL, usuário e senha do banco de variáveis de ambiente, com os valores atuais como padrão. Desligar `show-sql`.
- [x] Tirar `.github` do `.gitignore` (hoje impede versionar o CI) e criar o workflow que roda `./mvnw test`.
- [x] Desativar o CSRF: a autenticação é só por cabeçalho `Authorization`. Escrita sem token passa a dar 401.
- [x] Não redirecionar links antigos inválidos (`javascript:`, textos que não são URI): responder 404.
- [x] Gerar outro código em caso de colisão, com limite de tentativas. Hoje a violação de unicidade não é tratada.
- [x] Expirar os buckets ociosos em `Bucket4jRateLimitFilter`, cujo mapa cresce sem limite, e tornar o limite configurável.
- [x] Criar índice em `resources (username, created_at)`; a listagem filtra por `username`, que não tem índice.
- [x] Validar o tamanho de `Name` e `Email` na criação, no padrão de `Address.of`.
- [x] Testar `?sort=campoInexistente` e, se der 500, responder 400.

**Pronto quando:** o CI passa e os três últimos itens de "Problemas conhecidos" do `CLAUDE.md` foram removidos.

### Fase 2: Autenticação com Keycloak

- [x] Adicionar o Keycloak ao `compose.yaml`, com realm importado de arquivo versionado, e o Mailpit para receber os e-mails em desenvolvimento.
- [x] Configurar o realm: cadastro aberto, verificação de e-mail, recuperação de senha e proteção contra força bruta.
- [x] Criar o cliente público do React com PKCE, os escopos `resource:*`, o papel `USER` padrão e um mapper que grave os papéis no claim `roles`, na raiz do token (o Keycloak usa `realm_access.roles`).
- [x] Validar também a audiência do token na API, e configurar `jwk-set-uri` além do `issuer-uri`: dentro do Compose, a API e o navegador acessam o Keycloak por endereços diferentes.
- [x] Criar o cliente no primeiro acesso a `/api/customers/me`, com nome e e-mail do token, sem falhar em acessos simultâneos.
- [x] Remover a unicidade de `customers.email`: quem identifica é o `sub`, e uma conta recriada no Keycloak repetiria o e-mail.
- [x] Apagar os links junto com o cliente em `DeleteCustomerByUsername`. Hoje eles ficam órfãos e continuam redirecionando.

**Pronto quando:** uma pessoa se cadastra no Keycloak, e o token dela cria um link e lê `/api/customers/me`.

### Fase 3: API pronta para o frontend

- [x] Mover a API para `/api` e ajustar segurança, testes e `CLAUDE.md`.
- [x] Incluir o link curto completo na resposta (relação HAL `short`), a partir de uma URL base configurável.
- [x] Passar o `ResourceModelAssembler` ao `PagedResourcesAssembler` em `getAllResources`: os itens da lista vêm hoje sem link próprio.
- [x] Usar `server.forward-headers-strategy: native`. Sem isso, atrás do proxy, todos dividem o mesmo limite de requisições e os links HAL saem errados.
- [x] Publicar o contrato OpenAPI em desenvolvimento, após confirmar que o springdoc suporta o Spring Boot 4.1.

**Pronto quando:** os testes de integração passam com as rotas novas.

### Fase 4: Frontend em React (primeira versão completa)

- [x] Criar `frontend/`, com tipos gerados do contrato OpenAPI e lint, testes e build no CI.
- [x] Login, logout e renovação de sessão, com os tokens em memória.
- [x] Painel: criar, listar com paginação, editar, excluir com confirmação e copiar o link.
- [x] Perfil: ver os dados e editar o nome.
- [x] Estados de carregamento, lista vazia e erro (`ProblemDetail`, 401 e 429), em layout responsivo e acessível.
- [x] Página amigável para link inexistente, mantendo o status 404.
- [x] Imagens Docker da API e do frontend com nginx, no `compose.yaml`.
- [x] Testes: Vitest e Testing Library nos componentes, e Playwright no fluxo cadastro → criar link → acessar.

**Pronto quando:** `docker compose up` sobe tudo e o teste do Playwright passa. Aqui os dois objetivos do projeto estão cumpridos.

### Fase 5: Recursos de links

Cada item inclui API e tela. Com mais de um campo no formulário, a API informa qual deles foi recusado (`field` no `ProblemDetail`). A paginação do painel preserva o termo buscado no endereço.

- [x] **Alias personalizado:** ampliar `resources.code` (antes, 8 caracteres), limitar os caracteres, responder 409 se já existir e reservar palavras (`api`, `app`, `actuator`, `error`...) sem diferenciar maiúsculas.
- [x] **Expiração por data:** opcional; link expirado responde 410 com página própria.
- [x] **Título e busca** por título, código ou destino. A chave de `ResourcePageCache` precisa incluir o termo buscado.
- [x] **QR code** para baixar e **montador de UTM**, só no React.
- [x] **URLs longas:** aumentar para 2048 o limite de 255 caracteres do destino, que parâmetros UTM ultrapassam com facilidade.
- [x] **Bloqueio de destino:** recusar o próprio domínio, que criaria ciclos, e uma lista configurável de domínios.

Decisões: o alias só é escolhido na criação e diferencia maiúsculas, e o bloqueio de domínio vale também para os links que já existem, que passam a responder 404. O código de um link excluído nunca é reutilizado.

### Fase 6: Estatísticas

- [x] Criar a tabela `clicks`: link, data, domínio de origem, navegador, tipo de dispositivo e indicador de bot. **Não guardar o IP.**
- [x] Registrar o clique após o redirecionamento, ignorar `HEAD` e marcar bots, fora dos totais por padrão.
- [x] Endpoint de estatísticas por link e período, com a mesma regra de posse dos demais.
- [x] Tela com total, gráfico por dia, origens, navegadores e dispositivos.

Decisões: excluir o link apaga também os cliques. Os dias seguem o fuso de quem consulta, e o período vai até 366 dias. Da origem só se guarda o domínio, e o User-Agent é descartado depois de classificado. Os cliques são apagados depois de 400 dias, prazo configurável.

**Pronto quando:** um teste mostra que uma falha ao gravar o clique não afeta o redirecionamento.

### Fase 7: Preparação para publicar

- [x] Expor o Actuator só com `health` público, e usar logs estruturados.
- [x] Criar o perfil de produção sem credenciais padrão, com cabeçalhos de segurança (CSP) no nginx. A CSP precisa permitir o Keycloak em `connect-src` e `frame-src`, e a própria origem em `frame-ancestors`, usados na renovação do login.
- [x] Adaptar o nginx ao HTTPS: aceitar só os hosts conhecidos e corrigir `X-Forwarded-Port`, que antes supunha 80 quando o `Host` não trazia porta.
- [x] Reduzir os dados pessoais no log do nginx, que antes ligava cada visitante (IP, User-Agent e `Referer`) ao link acessado:
  - nos links curtos, truncar o IP e omitir o User-Agent e o `Referer`;
  - em `/api/` e `/app/`, manter o IP, útil contra abuso, e cortar a query do `Referer`;
  - tratar também o log de erros, que tem formato fixo e inclui o IP;
  - definir rotação: por tamanho, no Compose; o prazo por tempo cabe à hospedagem. Antes de publicar com fins comerciais, confirmar as exigências da LGPD e do Marco Civil, que pode obrigar a guardar registros de acesso por 6 meses.
- [x] Atualização automática de dependências (Dependabot) e `README.md` com arquitetura, capturas de tela e como rodar.

Decisões: o TLS termina em um proxy à frente do nginx, que só fala HTTP. O nginx não registra erros de requisição, porque o formato fixo traria o IP inteiro; o status continua no log de acesso. A origem do Keycloak na CSP vem do mesmo argumento de build que vai no JavaScript.

### Fase 8: HTTPS real e hospedagem

A fase 7 preparou a aplicação para ficar atrás de um proxy com TLS, mas isso só foi testado com requisições simuladas.

**Ambiente local com HTTPS**

- [ ] Criar `compose.https.yaml`, usado junto com o `compose.yaml` em um projeto separado (`-p shortener-https`), com volumes próprios e sem repetir as portas do ambiente comum.
- [ ] Colocar o Caddy à frente, com certificado de autoridade local e IP fixo na rede, informado em `TRUSTED_PROXIES`. Usar `app.shortener.localhost` e `login.shortener.localhost`: em sites diferentes, o navegador pode bloquear o cookie do Keycloak no iframe da renovação do login.
- [ ] Rodar a API com o perfil `prod`, senha no Redis e o emissor em https, buscando as chaves do Keycloak pela rede interna.
- [ ] Configurar o endereço público do Keycloak (`KC_HOSTNAME` e `KC_PROXY_HEADERS`) e aceitar no realm os endereços em https, sem manter duas cópias do arquivo.
- [ ] Documentar no `README.md` como subir o ambiente e como instalar e remover o certificado raiz do Caddy.

**Testes com HTTPS**

- [ ] Tornar configuráveis os endereços do Playwright, hoje fixos em `localhost`, e rodar o fluxo completo em https: cadastro, login, recarregar a página e sair, sem violação de CSP.
- [ ] Criar um script que confira:
  - o redirecionamento de http para https e o cabeçalho `Strict-Transport-Security`;
  - os links HAL e o link curto em https, sem porta interna;
  - que um `X-Forwarded-For` forjado não chega ao log nem ao rate limit;
  - que dois visitantes com IPs diferentes têm limites separados;
  - que só o Caddy é acessível de fora: nginx, API, banco, Redis e Mailpit não publicam portas além da própria máquina.

**Hospedagem (opcional)**

- [ ] Servidor com domínio, dois subdomínios e certificado público com renovação automática.
- [ ] Keycloak fora do modo de desenvolvimento, com banco próprio, senha de administrador forte, console restrito e SMTP real.
- [ ] Backup dos bancos da aplicação e do Keycloak, com uma restauração testada.
- [ ] Prazo de retenção dos logs, depois de confirmar as exigências da LGPD e do Marco Civil.
- [ ] Antes de abrir ao público, checar os destinos em um serviço de reputação de URLs.

**Pronto quando:** o Playwright e o script passam no ambiente local com HTTPS, com o certificado validado, e o `compose.yaml` comum continua funcionando como antes. A hospedagem não é exigida.

### Plano futuro: autenticação interna com 2FA

Substitui o Keycloak por um mecanismo próprio, depois das fases acima.

- [ ] Emitir os tokens com o Spring Authorization Server, mantendo OIDC com PKCE e os claims `sub`, `scope` e `roles`. Assim, a API e o React mudam pouco além do endereço do emissor.
- [ ] Guardar as credenciais em tabela separada de `customers`, com hash Argon2id ou bcrypt pelo `PasswordEncoder` do Spring Security. Nunca a senha em texto nem em log.
- [ ] Cadastro, login, verificação de e-mail e recuperação de senha, com tokens de uso único, prazo curto e gravados só como hash. As respostas não revelam se um e-mail existe.
- [ ] 2FA por aplicativo autenticador (TOTP): ativação por QR code, segredo cifrado no banco, bloqueio de reuso do código e códigos de recuperação de uso único, gravados como hash.
- [ ] Limitar tentativas por conta e por IP, tanto na senha quanto no 2FA, e exigir a senha novamente para desativar o 2FA.
- [ ] Rotação das chaves de assinatura, revogação de sessões e registro de eventos de segurança.
- [ ] Migrar os usuários preservando o `sub`, para que ninguém perca seus links. A senha é redefinida por e-mail.

**Pronto quando:** cadastro, login com 2FA e recuperação de conta passam em testes de integração, o `revisor-de-seguranca` não aponta falhas graves e um usuário migrado vê os links que já tinha.

Para permitir essa troca, as fases 2 a 4 usam só OIDC padrão, sem bibliotecas nem APIs exclusivas do Keycloak na API e no React. Se o 2FA for necessário antes, o próprio Keycloak já oferece TOTP por configuração.

## Fora do escopo por enquanto

- **Candidatos futuros:** senha no link, limite de cliques, tags, país do visitante.
- **Pouco retorno para este projeto:** domínio próprio por usuário, regras por país ou dispositivo, importação em massa, chaves de API.
- **Cache do redirecionamento:** a busca por `code` já usa índice único. Só vale se uma medição mostrar necessidade, pois exigiria invalidação ao editar, excluir e expirar.

## Base da pesquisa

Comparação de Bitly, TinyURL, Short.io, Rebrandly, Dub, Shlink, YOURLS e Kutt, em 30/12/2026:

- **Alias, expiração, QR code e estatísticas** aparecem na maioria dos produtos, por isso entram no roadmap.
- **Dub e Kutt** registram o clique fora do caminho do redirecionamento; Shlink e Dub usam 302 por padrão.
- **Kutt** não grava o IP, e o **Shlink** o anonimiza por padrão.
- **Bitly** responde 410 para link expirado.

A página de preços do TinyURL não abriu por completo; os dados dela vieram de resultados de busca.

## Verificação de cada fase

- `./mvnw test`, com o Docker em execução.
- Revisão pelo agente `revisor-de-arquitetura` e, em mudanças de API ou autenticação, também pelo `revisor-de-seguranca`.
- O critério "Pronto quando" da fase, se houver.
- A partir da fase 4, `docker compose up` e o fluxo completo no Playwright.
