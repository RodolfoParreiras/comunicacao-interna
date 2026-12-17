package br.gov.pmps.comunicacao.banco;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Catálogo de permissões do sistema, definido em código e sincronizado no banco a cada inicialização.
 * Cada permissão corresponde a uma funcionalidade. Não há perfis nem herança: um vínculo usuário-setor recebe
 * apenas as permissões básicas ao ser criado; as demais são concedidas individualmente pelo administrador
 * (privilégio mínimo). Novas permissões devem ser incluídas aqui.
 */
public final class CatalogoRbacSistema {

    /**
     * Permissão do catálogo.
     *
     * @param basica concedida automaticamente a todo novo vínculo
     * @param administrativa só pode ser concedida a contas do tipo Administrador (MFA obrigatório)
     */
    public record PermissaoSistema(String codigo, String categoria, String nome, String descricao, boolean basica, boolean administrativa) {
    }

    public static final List<PermissaoSistema> PERMISSOES = List.of(
            new PermissaoSistema("document.read", "Documentos", "Consultar documentos",
                    "Consultar as caixas e os documentos do setor e registrar ciência.", true, false),
            new PermissaoSistema("document.create", "Documentos", "Criar documentos",
                    "Criar e editar rascunhos e solicitar assinaturas de outros setores.", true, false),
            new PermissaoSistema("document.respond", "Documentos", "Responder documentos",
                    "Criar rascunhos de resposta vinculados a documentos recebidos.", true, false),
            new PermissaoSistema("document.sign", "Documentos", "Assinar documentos",
                    "Assinar documentos com confirmação de senha.", true, false),
            new PermissaoSistema("document.send", "Documentos", "Enviar documentos",
                    "Enviar documentos assinados aos destinatários.", true, false),
            new PermissaoSistema("document.cancel", "Documentos", "Cancelar documentos",
                    "Cancelar documentos enviados pelo setor, com motivo e confirmação de senha. O documento não é apagado.", false, false),
            new PermissaoSistema("reports.unit", "Gestão", "Relatórios",
                    "Consultar e exportar os relatórios operacionais do setor.", false, false),
            new PermissaoSistema("audit.read", "Gestão", "Auditoria",
                    "Consultar e exportar os eventos de auditoria e de autenticação.", false, true),
            new PermissaoSistema("institution.manage", "Configurações", "Configurações gerais",
                    "Alterar os dados da instituição, o brasão e a política de retenção.", false, true),
            new PermissaoSistema("secretariats.manage", "Configurações", "Secretarias",
                    "Cadastrar e editar secretarias.", false, true),
            new PermissaoSistema("units.manage", "Configurações", "Setores",
                    "Cadastrar e editar setores.", false, true),
            new PermissaoSistema("users.manage", "Configurações", "Usuários",
                    "Cadastrar e editar usuários e redefinir senha e autenticação em dois fatores.", false, true),
            new PermissaoSistema("memberships.manage", "Configurações", "Vínculos",
                    "Vincular usuários a setores e ativar ou inativar vínculos.", false, true),
            new PermissaoSistema("permissions.manage", "Configurações", "Permissões",
                    "Conceder e retirar permissões dos usuários do setor ativo.", false, true),
            new PermissaoSistema("document_types.manage", "Configurações", "Tipos documentais",
                    "Cadastrar e editar tipos documentais, numeração e modelos.", false, true),
            new PermissaoSistema("consent_terms.manage", "Configurações", "Termo de consentimento",
                    "Publicar novas versões do termo de consentimento e consultar quem as aceitou.", false, true));

    /** Permissões que dão acesso ao módulo de Configurações (leitura da estrutura organizacional). */
    public static final List<String> CONFIGURACOES = List.of("institution.manage", "secretariats.manage", "units.manage", "users.manage",
            "memberships.manage", "permissions.manage", "document_types.manage", "consent_terms.manage");

    private CatalogoRbacSistema() {
    }

    public static List<String> basicas() {
        return PERMISSOES.stream().filter(PermissaoSistema::basica).map(PermissaoSistema::codigo).toList();
    }

    public static List<String> codigos() {
        return PERMISSOES.stream().map(PermissaoSistema::codigo).toList();
    }

    public static Optional<PermissaoSistema> permissao(String codigo) {
        return PERMISSOES.stream().filter(permissao -> permissao.codigo().equals(codigo)).findFirst();
    }

    /** Insere ou atualiza o catálogo e remove permissões que deixaram de existir (com suas concessões). */
    public static void sincronizar(JdbcClient banco, TransactionTemplate transacao) {
        transacao.executeWithoutResult(estado -> {
            for (PermissaoSistema permissao : PERMISSOES) {
                boolean nova = banco.sql("""
                        insert into permissions (code, description) values (:codigo, :descricao)
                        on conflict (code) do nothing returning id
                        """)
                        .param("codigo", permissao.codigo())
                        .param("descricao", permissao.descricao())
                        .query(String.class)
                        .optional()
                        .isPresent();
                if (nova) {
                    // Administradores têm todas as permissões: uma permissão recém-criada chega a todos os vínculos deles.
                    banco.sql("""
                            insert into user_unit_permissions (user_id, unit_id, permission_id)
                            select uu.user_id, uu.unit_id, p.id from user_units uu join users u on u.id = uu.user_id
                            cross join permissions p where u.type = 'ADMIN' and p.code = :codigo
                            on conflict do nothing
                            """)
                            .param("codigo", permissao.codigo())
                            .update();
                } else {
                    banco.sql("update permissions set description = :descricao where code = :codigo")
                            .param("codigo", permissao.codigo())
                            .param("descricao", permissao.descricao())
                            .update();
                }
            }
            banco.sql("delete from user_unit_permissions where permission_id in (select id from permissions where code not in (:codigos))")
                    .param("codigos", codigos())
                    .update();
            banco.sql("delete from permissions where code not in (:codigos)").param("codigos", codigos()).update();
        });
    }
}
