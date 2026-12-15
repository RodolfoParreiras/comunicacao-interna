package br.gov.pmps.comunicacao.autenticacao;

import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.TermoConsentimento;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Registros do módulo de autenticação. Os nomes JSON seguem o contrato da interface web. */
public final class ModelosAutenticacao {

    private ModelosAutenticacao() {
    }

    /** Conta localizada pelo login, com os dados necessários à verificação de credenciais. */
    public record UsuarioAutenticacao(
            String id,
            String nome,
            String login,
            String email,
            TipoUsuario tipo,
            boolean ativo,
            SituacaoConta situacao,
            String hashSenha,
            boolean trocaSenhaObrigatoria,
            boolean mfaAtivo,
            String segredoMfaCifrado) {

        public UsuarioSessao paraSessao() {
            return new UsuarioSessao(id, nome, email, tipo, ativo, situacao, trocaSenhaObrigatoria, mfaAtivo);
        }
    }

    public record UsuarioSessao(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("email") String email,
            @JsonProperty("type") TipoUsuario tipo,
            @JsonProperty("active") boolean ativo,
            @JsonProperty("status") SituacaoConta situacao,
            @JsonProperty("passwordResetRequired") boolean trocaSenhaObrigatoria,
            @JsonProperty("mfaEnabled") boolean mfaAtivo) {
    }

    public record SessaoAutenticada(String id, Instant expiraEm, String setorAtualId, UsuarioSessao usuario) {
    }

    public record SetorDisponivel(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("secretariatName") String nomeSecretaria,
            @JsonProperty("isDefault") boolean padrao,
            @JsonProperty("readOnly") boolean apenasLeitura) {
    }

    public record NovaSessao(String usuarioId, String hashToken, Instant expiraEm, String setorAtualId, String agenteUsuario) {
    }

    public record ConfiguracaoMfa(boolean ativo, String segredoCifrado) {
    }

    public record EventoAutenticacao(
            String usuarioId,
            TipoEventoAutenticacao tipo,
            String identificacao,
            String agenteUsuario,
            Map<String, Object> metadados) {

        public static EventoAutenticacao de(String usuarioId, TipoEventoAutenticacao tipo, Map<String, Object> metadados) {
            return new EventoAutenticacao(usuarioId, tipo, null, null, metadados);
        }
    }

    /** Resposta das rotas de login e de sessão. */
    public record RespostaSessao(
            @JsonProperty("user") UsuarioSessao usuario,
            @JsonProperty("currentUnitId") String setorAtualId,
            @JsonProperty("availableUnits") List<SetorDisponivel> setoresDisponiveis,
            @JsonProperty("permissions") List<String> permissoes,
            @JsonProperty("expiresAt") Instant expiraEm,
            /** Versão vigente do termo de consentimento ainda não aceita pelo usuário (null quando não há pendência). */
            @JsonProperty("pendingConsentTerm") TermoConsentimento termoPendente) {
    }
}
