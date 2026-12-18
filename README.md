# Sistema de Comunicação Interna — PMPS

Nova plataforma de comunicação documental da Prefeitura Municipal de Paraíba do Sul. O projeto nasce como um monólito modular, com nova base documental e preservação do sistema legado apenas para consulta histórica.

## Estado atual

Esta primeira versão estabelece a fundação técnica:

- monorepo com aplicação web (React + TypeScript) e API em Java 21 (Spring Boot 3 + Maven);
- frontend React responsivo;
- API Spring Boot com endpoint de verificação de saúde;
- autenticação por sessão opaca revogável, sem token exposto ao JavaScript;
- senhas protegidas com Argon2id e limitação de tentativas de login;
- eventos de autenticação separados para auditoria;
- senha inicial padronizada armazenada somente como hash, com troca obrigatória no primeiro acesso;
- troca de setor validada contra vínculos ativos e recálculo de permissões;
- permissões próprias, uma por funcionalidade, concedidas diretamente a cada vínculo usuário-setor, sem perfis nem herança (privilégio mínimo): todo novo vínculo de conta comum recebe apenas as permissões básicas — consultar, criar, responder, assinar e enviar documentos — e as demais (relatórios, auditoria, configurações gerais, secretarias, setores, usuários, vínculos, permissões e tipos documentais) são concedidas pelo administrador pelo botão "Permissões" de cada usuário em Configurações › Usuários (modal com seletor dos setores vinculados ao usuário, não só o setor ativo do administrador); contas do tipo Administrador têm todas as permissões em todos os vínculos e podem ajustar as próprias livremente;
- módulo de Configurações separado da área operacional e dividido em Geral, Secretarias, Setores, Usuários e Tipos documentais, cada um liberado pela própria permissão; vínculos e permissões de cada usuário são gerenciados pelos botões "Vínculos" e "Permissões" da tabela de Usuários, em modais;
- termo de consentimento para uso do sistema: versões publicadas em Configurações › Termo de consentimento (permissão `consent_terms.manage`), imutáveis; enquanto houver versão vigente não aceita, o usuário só vê a tela de aceite; cada aceite fica registrado na Auditoria (ação "Termo de consentimento aceito") com usuário, versão, hash do texto, setor ativo, navegador e data/hora;
- o PDF oficial tem rodapé com endereço e telefone da secretaria de origem (cadastro opcional na secretaria); sem endereço ou telefone cadastrados, usa os da prefeitura configurados em Configurações › Instituição; o rodapé é congelado no envio;
- secretarias e setores não têm designação de secretário ou de chefe de setor (campos removidos na migração V29, por não terem efeito no sistema);
- cadastro institucional exige nome, login no padrão `primeironome.ultimonome`, CPF validado e cargo; e-mail e matrícula são opcionais;
- autenticação utiliza somente o login; o tipo da conta não concede permissões, mas apenas contas do tipo Administrador (com MFA obrigatório) podem receber permissões administrativas;
- barra superior institucional com nome, brasão configurável, setor atual, usuário e saída; menu lateral recolhível concentra as funcionalidades;
- configurações gerais versionadas para razão social, CNPJ, endereço (UF escolhida em lista com as 27 unidades federativas; dela vem o nome do Estado impresso na primeira linha do cabeçalho dos documentos, ex.: "Estado do Rio de Janeiro"), telefone, e-mails, site e brasão persistente;
- setores com situação Ativo, Apenas leitura ou Inativo; em Apenas leitura o setor apenas consulta os documentos que já recebeu ou enviou — não envia, não recebe, não assina, não responde nem registra ciência — e deixa de aparecer como destinatário;
- vínculos usuário-setor permanentes para fins históricos: podem ser inativados e reativados, mas nunca excluídos;
- relatório de auditoria "Usuários do setor" (Auditoria › Usuários do setor, permissão `audit.read`): lista os usuários ativos e/ou inativos de qualquer setor, com motivo da inatividade, situação da conta e do vínculo, verificação em duas etapas, último acesso e permissões no setor, exportável em CSV e sem CPF;
- administração técnica segregada do acesso ao conteúdo documental;
- PostgreSQL e esquema inicial para organização e RBAC por unidade;
- migrações versionadas com Flyway (os scripts SQL são os mesmos da versão anterior);
- lint, testes, verificação de tipos e build automatizados;
- PostgreSQL local via container.
- tipos documentais configuráveis com código, escopo de numeração, reinício anual, modelo de conteúdo e inativação auditada;
- sequências transacionais por escopo, protegidas por índice único para impedir numeração duplicada sob concorrência.
- núcleo documental com criação e edição de rascunhos, histórico imutável de versões e um ou mais setores destinatários ou envio para todos os demais setores ativos;
- envio atômico com reserva de numeração somente na conclusão da operação;
- caixas paginadas e pesquisáveis de recebidos, enviados e rascunhos, organizadas como submódulos no menu lateral;
- cancelamento de documento enviado (permissão `document.cancel`, não concedida por padrão, retirada em setores Apenas leitura): somente o setor de origem cancela, com motivo obrigatório (10 a 500 caracteres) e confirmação de senha; o documento nunca é apagado — passa à situação Cancelado, sai de Recebidos, Enviados, do painel e dos relatórios, fica na caixa Cancelados (origem e destinatários), o PDF continua disponível com faixa e marca d'água "CANCELADO", o validador público informa o cancelamento e o número reservado não é reaproveitado; o cancelamento é irreversível (gatilho no banco) e registrado na Auditoria como evento crítico;
- documentos internos não podem ser destinados ao próprio setor e somente podem ser enviados depois da assinatura eletrônica da versão atual;
- a assinatura bloqueia a edição do rascunho e protege criptograficamente conteúdo, tipo, assunto, prazo, origem e destinatários;
- o envio de anexos aos documentos foi retirado; anexos registrados anteriormente continuam preservados, com download autorizado e hash incorporado à assinatura;
- editor de conteúdo formatado com títulos, estilos, alinhamento, listas, links, tabelas e imagens locais sanitizadas;
- geração de PDF A4 com fonte incorporada, cabeçalho e brasão institucionais, identificação do tipo, número e sigla de origem, destinatários, assunto, elaborador, assinaturas e paginação;
- assinatura eletrônica institucional vinculada criptograficamente à versão exata do documento, com trilha de auditoria, código de autenticidade, QR Code e validador público sem exposição do conteúdo; o quadro de autenticidade (QR Code e código) fica sempre no pé da última página, logo acima do rodapé, e vai sozinho para uma nova página quando não cabe abaixo do conteúdo; o validador mostra todos os assinantes do documento (nome, cargo, setor, data e situação de cada assinatura), sem expor o código de validação das demais; quando o documento é cancelado, todas as suas assinaturas passam a constar como inválidas no validador;
- primeira visualização registrada internamente por usuário e setor, para controle de não lidos e auditoria, sem exibir no documento a lista de quem o visualizou;
- painel inicial alimentado por dados reais do setor ativo, com não lidos, ciências pendentes, prazos em até sete dias, rascunhos e recebimentos recentes;
- acesso direto ao Início pela barra superior e central de notificações do setor, com alertas de documentos não lidos, prazos próximos e vencidos;
- documentos vencidos identificados automaticamente, com indicador no painel e filtro próprio na caixa de recebidos;
- relatório operacional autorizado por setor e período, com volumes recebidos e enviados, ciências, pendências, vencimentos, tempo médio de ciência e consolidação por tipo documental;
- módulo administrativo de auditoria protegido por `audit.read`, limitado ao setor ativo, com filtros por período, usuário, ação e recurso, paginação e exposição mínima de dados;
- painel de segurança da auditoria com eventos administrativos e de autenticação, classificação de severidade, indicadores críticos das últimas 24 horas e exportação CSV protegida;
- autenticação em duas etapas obrigatória para administradores, compatível com aplicativos TOTP, com segredo cifrado e auditoria de ativação;
- redefinição administrativa de senha e MFA com revogação imediata das sessões, novo cadastro obrigatório e evento crítico de auditoria;
- política institucional de retenção configurável em modo conservador, sem exclusão automática de documentos, anexos ou eventos;
- backup automático conjunto do PostgreSQL e anexos, criptografado com chave exclusiva, hash de integridade, retenção operacional e restauração manual protegida;
- retenção conservadora sem qualquer exclusão automática de documentos ou eventos enquanto os prazos legais institucionais não forem formalizados;
- relatório operacional exportável em CSV UTF-8 compatível com planilhas, com proteção contra injeção de fórmulas, e versão institucional para impressão em A4;
- documentos enviados preservam a estrutura institucional vigente no envio (razão social, cidade, brasão, tipo documental, secretaria e setor de origem, destinatários, cargo do elaborador e setor dos assinantes), sem refletir alterações posteriores das configurações;
- bloco de assinaturas: o elaborador disponibiliza o rascunho para outros setores assinarem; qualquer servidor do setor convidado com permissão de assinatura conclui a solicitação, o envio fica bloqueado enquanto houver pendências, solicitações pendentes podem ser canceladas (nunca excluídas) e o setor que assinou mantém acesso somente de leitura ao documento enviado;

## Pré-requisitos

- Docker Desktop, para executar o projeto completo em containers e a suíte de testes da API;
- Node.js 22 ou superior e pnpm 11, para desenvolver a interface web;
- JDK 21, somente para executar a API fora de containers (o Maven é obtido pelo `apps/api/mvnw`).

## Executar tudo com Docker

1. Copie `.env.example` para `.env` e altere a senha do PostgreSQL.
2. Execute `docker compose up --build -d`.
3. Acesse `http://localhost:8888`.

A API fica disponível pelo mesmo endereço, no caminho `/api`. Por exemplo, a verificação de saúde responde em `http://localhost:8888/api/v1/health`.

O Compose padrão é destinado à homologação local e publica a interface somente em `127.0.0.1`. Para uma implantação protegida por proxy TLS, use também `compose.production.yaml`; esse arquivo recusa a inicialização quando a origem HTTPS ou os segredos obrigatórios não estiverem definidos:

```bash
docker compose -f compose.yaml -f compose.production.yaml up -d
```

As camadas externas obrigatórias — WAF/mitigação de DDoS, antimalware nos equipamentos e servidores, cópia imutável externa dos backups, EDR e monitoração centralizada — estão descritas em `SECURITY.md`.

As migrações do banco (Flyway) são aplicadas automaticamente antes de a API aceitar requisições. Bancos criados pela versão anterior, em Node.js/Drizzle, são reconhecidos: as 27 migrações já aplicadas viram a linha de base do Flyway e somente as novas são executadas. Para acompanhar a inicialização, use `docker compose logs -f`. Para encerrar os containers sem apagar os dados, use `docker compose down`.

### Backup e restauração

O serviço `backup` cria um pacote criptografado do PostgreSQL e do volume de anexos ao iniciar e repete a operação conforme `BACKUP_INTERVAL_HOURS`. Os arquivos ficam em `backups/`, acompanhados do respectivo SHA-256. Configure em `.env`:

- `BACKUP_ENCRYPTION_PASSPHRASE`: chave aleatória exclusiva, armazenada também no cofre institucional;
- `BACKUP_INTERVAL_HOURS`: intervalo entre cópias, padrão 24 horas;
- `BACKUP_RETENTION_DAYS`: retenção operacional dos pacotes, padrão 30 dias.

Para criar uma cópia extraordinária: `docker compose run --rm -e BACKUP_RUN_ONCE=true backup`.

A restauração substitui a base e os anexos atuais. Antes dela, crie e preserve um backup extraordinário, interrompa `api` e `web`, defina `BACKUP_FILE` com somente o nome do pacote e `RESTORE_CONFIRMATION=RESTAURAR_DADOS_PMPS`, e execute `docker compose --profile tools run --rm restore`. Depois, reinicie com `docker compose up -d` e valide a saúde e o acesso. Nunca execute a restauração sem janela de manutenção e autorização formal.

> A pasta local facilita a homologação, mas não é cópia externa. Em produção, replique os pacotes criptografados para armazenamento institucional separado, com controle de acesso e teste periódico de restauração.

### Implantar em produção (servidor)

A configuração de produção fica num `docker-compose.yml` próprio do servidor, **fora do repositório** (ele contém os segredos), na pasta acima do clone — por exemplo `/opt/docker/cominterna/docker-compose.yml` com o código em `/opt/docker/cominterna/comunicacao-interna`. Não é usado `.env`.

1. Dentro do clone, gere o arquivo com segredos aleatórios: `sh deploy/gerar-compose.sh IP_DO_SERVIDOR [PORTA]`. O script parte de `deploy/docker-compose.modelo.yml`, grava `../docker-compose.yml` com permissão 600, cria `../backups` e nunca sobrescreve um arquivo existente.
2. Guarde uma cópia do arquivo gerado num cofre de senhas.
3. Na pasta de cima (`cd ..`), execute `docker compose up -d --build` e confira `docker compose ps`.
4. Crie o primeiro administrador (seção abaixo).

Para atualizar: `git -C comunicacao-interna pull && docker compose up -d --build`, sempre na pasta do `docker-compose.yml`. Ajustes de configuração (origem, porta, cookie seguro com TLS) são feitos diretamente nesse arquivo.

### Criar o primeiro administrador (produção)

Nenhum usuário administrador é definido no `.env`. Com o PostgreSQL em execução, quem opera o servidor cria a conta de forma interativa:

```bash
docker compose run --rm --no-deps api criar-administrador
```

O comando pede nome, login (`nome.sobrenome`), e-mail opcional e o setor (um setor ativo existente ou uma nova secretaria e setor), mostra um resumo e pede confirmação. A senha é **gerada aleatoriamente** (20 caracteres), exibida uma única vez no terminal e nunca gravada em arquivo, variável de ambiente ou log. No primeiro acesso o sistema exige a troca da senha, o aceite do termo de consentimento e o cadastro do MFA. A conta recebe todas as permissões no setor escolhido e a criação é registrada na auditoria (`ADMIN_ACCOUNT_BOOTSTRAPPED`). O comando nunca altera contas existentes (login ou e-mail repetido encerra sem mudanças) e, se já houver administrador ativo, exige a confirmação digitada `CRIAR ADMINISTRADOR` — nesse caso prefira criar contas pela tela Configurações › Usuários. Entregue a senha temporária pessoalmente ao titular e limpe o histórico do terminal.

### Preparar dados sintéticos de homologação

Execute `docker compose --profile tools run --rm seed`. O processo é idempotente e cria somente uma secretaria, um setor e um administrador (`administrador.homologacao`) identificados como dados de teste. A cada execução o administrador de homologação recebe uma nova senha temporária aleatória, exibida uma única vez, que deve ser trocada no primeiro acesso.

O seed recusa execução quando `NODE_ENV` não é `development`. Ele não faz parte da inicialização normal e nunca deve ser usado para cadastrar pessoas reais ou preparar produção.

> O volume `postgres_data` preserva o banco entre reinicializações. O comando `docker compose down -v` também remove esse volume e deve ser usado somente quando houver intenção de apagar a base local.

O Compose principal publica somente o frontend em `127.0.0.1`; PostgreSQL e API permanecem acessíveis apenas na rede interna dos containers. Para implantação institucional, use proxy reverso com TLS, defina `COOKIE_SECURE=true`, configure `WEB_ORIGIN` com o endereço HTTPS real e substitua todas as credenciais de exemplo.

## Executar em modo de desenvolvimento local

1. Copie `.env.example` para `.env`.
2. Inicie apenas o PostgreSQL com `docker compose -f compose.yaml -f compose.dev.yaml up -d postgres`. Nesse modo, ele fica disponível somente em `127.0.0.1:5433`.
3. Exporte as variáveis do `.env` no terminal (a API lê somente variáveis de ambiente) e inicie a API com `apps/api/mvnw -f apps/api/pom.xml spring-boot:run` (`mvnw.cmd` no Windows). As migrações são aplicadas na inicialização.
4. Instale as dependências da interface com `pnpm install` e inicie-a com `pnpm dev`.

O frontend ficará disponível em `http://localhost:5173` e a API em `http://localhost:3333`. A verificação de saúde responde em `GET /api/v1/health`.

## Comandos de qualidade

- `pnpm lint`, `pnpm typecheck`, `pnpm test` e `pnpm build`: verificações da interface web;
- `pnpm check:api`: compila a API e executa a suíte JUnit dentro do Docker (o build falha se algum teste falhar);
- `pnpm check`: executa todas as verificações anteriores.

## Arquitetura da API (Java)

A API fica em `apps/api` e segue a organização por módulos, com nomes em português e padrões de projeto (GoF) aplicados onde resolvem um problema real:

| Pacote | Responsabilidade | Padrões |
| --- | --- | --- |
| `autenticacao` | login, sessão opaca, troca de senha e MFA TOTP | Adapter (`CodificadorSenhaArgon2` sobre o Argon2 do Spring Security) |
| `autorizacao` | permissões por usuário-setor e controle de acesso de cada rota | Chain of Responsibility (`VerificadorSessao` → `VerificadorTrocaSenha` → `VerificadorMfaAdministrador` → `VerificadorPermissaoSetor`) |
| `documento` | rascunhos, assinaturas, envio, recebimento, anexos já registrados (somente leitura), PDF e relatórios | State (`DocumentoEstado` e subclasses), Strategy + Composite (`CaixaDocumental`), Builder (`RetratoEmissaoBuilder`) |
| `tipodocumental` | tipos documentais e escopo da numeração | Strategy + Singleton (`EscopoNumeracao`) |
| `organizacao`, `auditoria` | estrutura organizacional, configurações institucionais e trilhas de auditoria | Template Method (`ExportadorCsv` nas exportações CSV) |
| `comum`, `seguranca`, `banco`, `configuracao` | validação, erros, filtros HTTP, limites, migrações e montagem dos componentes | Factory Method (`TipoArquivo`), Singleton (`Json`) |

Cada módulo tem um controlador, uma interface de repositório e a implementação JDBC (`Repositorio*Jdbc`, SQL explícito com `JdbcClient`). Os testes (`apps/api/src/test`) montam a aplicação completa sobre repositórios falsos, sem banco, e incluem amostras geradas pela versão anterior para garantir que senhas Argon2id, segredos MFA cifrados e assinaturas existentes continuam válidos.

A interface web não mudou: a API mantém as mesmas rotas, os mesmos formatos JSON, o mesmo cookie de sessão e as mesmas variáveis de ambiente (inclusive `NODE_ENV`, que define o modo de execução). A versão anterior da API, em Node.js, está preservada em `backups/api-node-2026-11-11` (fora do controle de versão).

## Próxima etapa

Executar a homologação institucional, preparar a migração dos cadastros legados autorizados e concluir a infraestrutura de produção com TLS, monitoramento e cópia externa dos backups.

> A assinatura atual é uma assinatura eletrônica institucional baseada em identidade autenticada, hash SHA-256, prova HMAC e auditoria. Para uso em fluxos que exijam assinatura qualificada ICP-Brasil, será necessária integração posterior com certificado digital ou provedor credenciado.

## Decisões pendentes do projeto

As regras de destinatários externos, assinatura qualificada ICP-Brasil e os valores legais definitivos da política de retenção serão formalizados antes da produção. O encaminhamento de documentos recebidos entre setores não faz parte do fluxo definido para este sistema.

Antes de qualquer implantação fora do ambiente de testes, defina `DOCUMENT_SIGNING_SECRET` com um valor aleatório exclusivo de pelo menos 32 caracteres, preserve-o em cofre de segredos e mantenha cópia de segurança. A troca desse segredo invalida a verificação criptográfica de assinaturas existentes.

Defina também `MFA_ENCRYPTION_SECRET` com outro valor aleatório e independente, armazenado no mesmo cofre. A perda ou troca desse segredo impede a leitura das configurações MFA já cadastradas e exigirá recuperação administrativa das contas afetadas.

Preserve `BACKUP_ENCRYPTION_PASSPHRASE` em cofre e cópia de contingência separada. Sem essa chave, os backups não podem ser restaurados; sua troca não recriptografa os pacotes antigos.
