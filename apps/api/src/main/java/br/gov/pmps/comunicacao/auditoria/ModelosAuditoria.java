package br.gov.pmps.comunicacao.auditoria;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Registros do módulo de auditoria. Os nomes JSON seguem o contrato da interface web. */
public final class ModelosAuditoria {

    private ModelosAuditoria() {
    }

    public record FiltrosAuditoria(String fonte, String busca, String acao, String tipoRecurso, Instant dataInicial, Instant dataFinal,
            int pagina, int tamanhoPagina) {

        public FiltrosAuditoria comPaginacao(int novaPagina, int novoTamanho) {
            return new FiltrosAuditoria(fonte, busca, acao, tipoRecurso, dataInicial, dataFinal, novaPagina, novoTamanho);
        }
    }

    public record EventoAuditoria(
            @JsonProperty("id") String id,
            @JsonProperty("source") String fonte,
            @JsonProperty("severity") String severidade,
            @JsonProperty("actorUserName") String nomeUsuario,
            @JsonProperty("actorLogin") String loginUsuario,
            @JsonProperty("action") String acao,
            @JsonProperty("resourceType") String tipoRecurso,
            @JsonProperty("resourceId") String recursoId,
            @JsonProperty("createdAt") Instant criadoEm) {
    }

    public record PaginaAuditoria(
            @JsonProperty("items") List<EventoAuditoria> itens,
            @JsonProperty("total") long total,
            @JsonProperty("page") int pagina,
            @JsonProperty("pageSize") int tamanhoPagina) {
    }

    public record ResumoSeguranca(
            @JsonProperty("loginFailures24h") long falhasLogin24h,
            @JsonProperty("accessDenied24h") long acessosNegados24h,
            @JsonProperty("permissionChanges24h") long alteracoesPermissao24h,
            @JsonProperty("criticalEvents24h") long eventosCriticos24h) {

        @JsonProperty("retentionMode")
        public String modoRetencao() {
            return "NO_AUTOMATIC_DELETION";
        }
    }

    /** Setor disponível para o relatório de usuários (inclui setores inativos, para fins de auditoria). */
    public record SetorRelatorio(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("acronym") String sigla,
            @JsonProperty("secretariatName") String secretaria,
            @JsonProperty("active") boolean ativo) {
    }

    /** Usuário vinculado (ou que já foi vinculado) a um setor. Nunca inclui CPF. */
    public record UsuarioSetor(
            @JsonProperty("userId") String usuarioId,
            @JsonProperty("name") String nome,
            @JsonProperty("login") String login,
            @JsonProperty("jobTitle") String cargo,
            @JsonProperty("accountType") String tipoConta,
            @JsonProperty("accountActive") boolean contaAtiva,
            @JsonProperty("accountStatus") String situacaoConta,
            @JsonProperty("mfaEnabled") boolean mfaAtivo,
            @JsonProperty("membershipActive") boolean vinculoAtivo,
            @JsonProperty("isDefault") boolean padrao,
            @JsonProperty("linkedAt") Instant vinculadoEm,
            @JsonProperty("statusChangedAt") Instant situacaoAlteradaEm,
            @JsonProperty("statusChangedBy") String situacaoAlteradaPor,
            @JsonProperty("lastLoginAt") Instant ultimoAcesso,
            @JsonProperty("permissions") List<String> permissoes) {

        /** Ativo no setor: conta ativa (habilitada e com situação ACTIVE) e vínculo ativo. */
        @JsonProperty("situation")
        public String situacao() {
            return contaAtiva && "ACTIVE".equals(situacaoConta) && vinculoAtivo ? "ACTIVE" : "INACTIVE";
        }

        /** Motivo legível da inatividade, ou null quando o usuário está ativo no setor. */
        @JsonProperty("inactiveReason")
        public String motivoInatividade() {
            if ("ACTIVE".equals(situacao())) {
                return null;
            }
            List<String> motivos = new java.util.ArrayList<>();
            if (!vinculoAtivo) {
                motivos.add("Vínculo inativo");
            }
            if (!contaAtiva || "INACTIVE".equals(situacaoConta)) {
                motivos.add("Conta inativa");
            } else if ("BLOCKED".equals(situacaoConta)) {
                motivos.add("Conta bloqueada");
            } else if ("PENDING".equals(situacaoConta)) {
                motivos.add("Conta pendente de ativação");
            }
            return String.join("; ", motivos);
        }
    }

    public record TotaisUsuariosSetor(
            @JsonProperty("total") long total,
            @JsonProperty("active") long ativos,
            @JsonProperty("inactive") long inativos) {
    }

    public record RelatorioUsuariosSetor(
            @JsonProperty("unit") SetorRelatorio setor,
            @JsonProperty("situation") String situacao,
            @JsonProperty("generatedAt") Instant geradoEm,
            @JsonProperty("totals") TotaisUsuariosSetor totais,
            @JsonProperty("items") List<UsuarioSetor> itens) {
    }

    private static final Set<String> CRITICAS = Set.of("ACCESS_DENIED", "USER_UNIT_PERMISSION_GRANTED", "USER_UNIT_PERMISSION_REVOKED",
            "USER_PERMISSION_OVERRIDE_CHANGED", "USER_UNIT_ROLE_GRANTED",
            "USER_PASSWORD_RESET", "USER_MFA_RESET", "ADMIN_ACCOUNT_BOOTSTRAPPED", "DOCUMENT_CANCELLED");
    private static final Set<String> ATENCAO = Set.of("LOGIN_FAILURE", "SESSION_REVOKED", "USER_UPDATED", "USER_UNIT_UPDATED", "DOCUMENT_SIGNED",
            "RETENTION_POLICY_UPDATED");

    /** Severidade apresentada na auditoria para cada ação. */
    public static String severidade(String acao) {
        if (CRITICAS.contains(acao)) {
            return "CRITICAL";
        }
        if (ATENCAO.contains(acao)) {
            return "ATTENTION";
        }
        return "INFO";
    }
}
