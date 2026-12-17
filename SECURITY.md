# Segurança do Sistema de Comunicação Interna

Este sistema deve ser tratado como aplicação institucional com documentos restritos e dados pessoais. Segurança é requisito funcional e não uma etapa posterior de publicação.

## Controles implementados

- senhas com Argon2id e parâmetros atualizáveis;
- sessões opacas geradas com fonte criptográfica e armazenadas somente como SHA-256 no banco;
- cookies `HttpOnly` e `SameSite=Strict`, com modo `Secure` configurável;
- sessões com expiração e revogação explícita;
- tokens de ativação aleatórios, armazenados somente como hash, com expiração e uso único;
- login com limite de tentativas e mensagem genérica contra enumeração de contas;
- trilha independente de sucessos, falhas e encerramentos de autenticação;
- cabeçalhos HTTP de segurança e política de conteúdo restritiva;
- limitação global de requisições na API, limitação independente por conta no login e limites específicos para configuração/confirmação de MFA;
- proxy com limites de conexão, rajada, tempo de leitura, cabeçalhos e corpo, além de sobrescrita do IP encaminhado para impedir falsificação do endereço usado no controle de abuso;
- logs estruturados com ocultação preventiva de cookies, cabeçalhos de autorização, senhas e códigos MFA;
- API e banco não publicados externamente pelo Compose;
- redes Docker segmentadas entre borda, aplicação e dados, com redução de capacidades, processos e memória dos serviços;
- autorização validada no backend e negada por padrão;
- privilégio mínimo: não há perfis nem permissões herdadas; cada vínculo usuário-setor possui apenas as permissões concedidas diretamente, começando pelas básicas de comunicação (contas de Administrador, que exigem MFA, recebem todas e podem alterar as próprias); concessões e retiradas podem ser feitas em qualquer setor ao qual o usuário esteja vinculado (não apenas no setor ativo do administrador), nunca sobre a própria conta, e são registradas na auditoria (`USER_UNIT_PERMISSION_GRANTED`/`USER_UNIT_PERMISSION_REVOKED`);
- a inativação de vínculo interrompe imediatamente as permissões do setor e registra autor/data; exclusões de vínculos usuário-setor são bloqueadas também no PostgreSQL;
- o uso do sistema exige o aceite da versão vigente do termo de consentimento (verificado no servidor em toda rota protegida); as versões não podem ser alteradas nem excluídas (trigger no banco); cada aceite é registrado somente na trilha de auditoria, com versão, hash SHA-256 do texto aceito, setor ativo e navegador; o endereço IP não é registrado;
- não existem designações organizacionais (secretário ou chefe de setor): todo acesso depende exclusivamente de vínculo ativo e de permissões concedidas ao vínculo;
- CPF é normalizado e validado no backend, possui restrição de unicidade e não é retornado na listagem organizacional nem gravado na auditoria;
- o upload do brasão aceita apenas PNG, JPEG ou WebP validado por assinatura binária, limitado a 2 MB e armazenado em volume persistente fora dos arquivos públicos da aplicação;
- o sistema não recebe mais anexos documentais (a rota de envio e a permissão `attachment.manage` foram retiradas); os anexos registrados anteriormente seguem com download autenticado, hash SHA-256 incorporado à assinatura e sem exclusão operacional, preservando integridade e auditoria;
- alterações dos dados institucionais e do brasão exigem `institution.manage` e geram eventos de auditoria;
- permissões administrativas (auditoria e todas as de Configurações) só podem ser concedidas a contas do tipo Administrador, que exigem MFA; ao rebaixar a conta para Usuário, essas permissões são retiradas de todos os vínculos e o evento é auditado.
- administradores devem ativar MFA TOTP antes de acessar módulos operacionais; o segredo é cifrado com AES-256-GCM e não existem códigos alternativos de acesso;
- redefinições administrativas de senha ou MFA não revelam segredos, revogam sessões existentes, exigem novo cadastro pelo usuário e são classificadas como eventos críticos de auditoria;
- a assinatura de documento exige reautenticação pela senha do usuário; a validação ocorre somente no servidor, falhas usam resposta genérica, são auditadas e sofrem limitação de tentativas;
- backups reúnem banco e anexos, são cifrados com AES-256-CBC e PBKDF2 de 200 mil iterações, recebem hash SHA-256 independente e somente podem ser restaurados com confirmação operacional explícita;
- a política de retenção é auditada e permanece tecnicamente impedida de habilitar exclusão automática durante a homologação;
- a API recusa iniciar em produção com segredos padrão do código ou de exemplo do `.env.example` (`DOCUMENT_SIGNING_SECRET`, `MFA_ENCRYPTION_SECRET`) e com senha do banco curta ou de exemplo;
- o login exige correspondência exata e as pesquisas tratam `%` e `_` como texto literal, sem curingas de LIKE;

## Requisitos obrigatórios antes de produção

1. Publicar somente atrás de TLS e definir `COOKIE_SECURE=true`.
2. Configurar `WEB_ORIGIN` com a origem HTTPS exata, sem curingas.
3. Substituir credenciais de exemplo e armazenar segredos fora do repositório. Nenhuma conta de administrador é definida por variável de ambiente: o primeiro administrador é criado com `criar-administrador` (interativo, senha temporária aleatória exibida uma única vez, troca de senha e MFA obrigatórios no primeiro acesso, registro em auditoria).
4. Definir e proteger `MFA_ENCRYPTION_SECRET` e formalizar a recuperação administrativa auditada de contas em caso de perda do autenticador.
5. Definir processo formal de ativação, recuperação e desligamento de contas.
6. Validar RBAC por unidade com testes de acesso horizontal e vertical.
7. Aprovar formalmente os valores de retenção para sessões, eventos, documentos, anexos e backups.
8. Replicar backups para armazenamento externo institucional e repetir o teste de restauração antes do corte.
9. Não expor PostgreSQL, storage ou a porta interna da API à internet.
10. Ativar HSTS somente depois que o domínio operar integralmente em HTTPS.
11. Executar com `docker compose -f compose.yaml -f compose.production.yaml up -d`; o arquivo de produção exige origem HTTPS, cookie seguro e segredos sem valores de fallback.
12. Colocar a publicação atrás de firewall/WAF ou serviço institucional de mitigação de DDoS. Os limites locais protegem recursos, mas não absorvem ataques volumétricos contra o enlace.
13. Caso o envio de anexos volte a ser habilitado, integrar antivírus/antimalware ao fluxo, com quarentena até o resultado da inspeção. Validação de assinatura binária e extensão não substitui varredura de malware.
14. Manter ao menos uma cópia cifrada, imutável ou offline e externa ao servidor, com credenciais separadas, alertas de falha e restaurações periódicas testadas.
15. Adotar MFA para todos os usuários e planejar WebAuthn/FIDO2 para funções críticas. TOTP reduz invasões por senha, mas não é resistente a páginas falsas com retransmissão em tempo real.
16. Centralizar logs em repositório somente de acréscimo/SIEM e alertar sobre rajadas de falhas, bloqueios, alterações de permissão, redefinições de credenciais e acessos negados.
17. Proteger estações e servidores com EDR, correções automáticas, restrição de privilégios locais e bloqueio de macros/executáveis não autorizados.
18. Realizar análise de dependências e imagens em cada versão, revisão alinhada ao OWASP ASVS 5.0 e teste de intrusão independente antes da entrada em produção.
19. Aprovar e exercitar um plano de resposta a incidentes com responsáveis, isolamento, preservação de evidências, comunicação e recuperação.

## Limites das proteções da aplicação

- phishing depende também de treinamento, identidade visual consistente, proteção do domínio e autenticação resistente a phishing;
- malware e ransomware exigem proteção dos equipamentos, rede, identidades e backups, além dos controles de arquivos feitos pelo sistema;
- DDoS distribuído deve ser filtrado antes de alcançar o servidor ou o link da Prefeitura;
- nenhuma revisão elimina todo risco: atualizações, monitoração, testes e resposta a incidentes são controles permanentes.

## Regras para desenvolvimento

- nenhuma conta compartilhada ou senha padrão;
- nenhum segredo, senha, token ou conteúdo documental em logs;
- toda leitura e mutação verifica usuário, unidade ativa e permissão no servidor;
- administradores técnicos não recebem acesso automático ao conteúdo sigiloso;
- documentos enviados e eventos de auditoria não são apagados por rotinas operacionais; um documento enviado por engano é cancelado (situação CANCELLED, com motivo, responsável e data, irreversível e auditado), nunca excluído;
- dependências novas exigem justificativa, versão travada e revisão de vulnerabilidades;
- falhas retornam mensagens seguras ao cliente e detalhes apenas nos logs internos controlados.

## Comunicação de vulnerabilidades

Não registre credenciais, dados pessoais ou conteúdo documental em chamados comuns. Incidentes devem seguir o canal institucional definido pela Prefeitura e preservar evidências para análise.
