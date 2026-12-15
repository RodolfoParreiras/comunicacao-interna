package br.gov.pmps.comunicacao.autenticacao;

import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.ConfiguracaoMfa;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.NovaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SetorDisponivel;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioSessao;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.comum.Tempo;

public class RepositorioAutenticacaoJdbc implements RepositorioAutenticacao {

    private final JdbcClient banco;
    private final TransactionTemplate transacao;
    private final CodificadorSenha codificador;

    public RepositorioAutenticacaoJdbc(JdbcClient banco, TransactionTemplate transacao, CodificadorSenha codificador) {
        this.banco = banco;
        this.transacao = transacao;
        this.codificador = codificador;
    }

    @Override
    public UsuarioAutenticacao buscarUsuarioPorLogin(String login) {
        // Comparação exata (sem curingas de LIKE) e insensível a maiúsculas.
        return banco.sql("""
                select id, name, login, email, type::text as type, active, status::text as status, password_hash,
                       password_reset_required, mfa_enabled, mfa_secret_encrypted
                from users where lower(login) = :login limit 1
                """)
                .param("login", login.trim().toLowerCase(java.util.Locale.ROOT))
                .query((linha, numero) -> new UsuarioAutenticacao(
                        linha.getString("id"), linha.getString("name"), linha.getString("login"), linha.getString("email"),
                        TipoUsuario.doCodigo(linha.getString("type")), linha.getBoolean("active"), SituacaoConta.doCodigo(linha.getString("status")),
                        linha.getString("password_hash"), linha.getBoolean("password_reset_required"), linha.getBoolean("mfa_enabled"),
                        linha.getString("mfa_secret_encrypted")))
                .optional()
                .orElse(null);
    }

    @Override
    public boolean verificarSenhaUsuario(String usuarioId, String senha) {
        String hash = banco.sql("select password_hash from users where id = :id::uuid")
                .param("id", usuarioId)
                .query(String.class)
                .optional()
                .orElse(null);
        return codificador.verificar(hash, senha);
    }

    @Override
    public String buscarSetorPadrao(String usuarioId) {
        return banco.sql("""
                select unit_id from user_units where user_id = :usuario::uuid and active
                order by is_default desc limit 1
                """)
                .param("usuario", usuarioId)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    @Override
    public void criarSessao(NovaSessao sessao) {
        banco.sql("""
                insert into sessions (user_id, token_hash, expires_at, current_unit_id, user_agent)
                values (:usuario::uuid, :hash, :expira, :setor::uuid, :agente)
                """)
                .param("usuario", sessao.usuarioId())
                .param("hash", sessao.hashToken())
                .param("expira", Tempo.sql(sessao.expiraEm()))
                .param("setor", sessao.setorAtualId())
                .param("agente", sessao.agenteUsuario())
                .update();
    }

    @Override
    public SessaoAutenticada buscarSessao(String hashToken, Instant agora) {
        return banco.sql("""
                select s.id, s.expires_at, s.current_unit_id, u.id as user_id, u.name, u.email, u.type::text as type, u.active,
                       u.status::text as status, u.password_reset_required, u.mfa_enabled
                from sessions s inner join users u on u.id = s.user_id
                where s.token_hash = :hash and s.revoked_at is null and s.expires_at > :agora
                  and u.status = 'ACTIVE' and u.active
                limit 1
                """)
                .param("hash", hashToken)
                .param("agora", Tempo.sql(agora))
                .query((linha, numero) -> new SessaoAutenticada(
                        linha.getString("id"), Tempo.ler(linha, "expires_at"), linha.getString("current_unit_id"),
                        new UsuarioSessao(linha.getString("user_id"), linha.getString("name"), linha.getString("email"),
                                TipoUsuario.doCodigo(linha.getString("type")), linha.getBoolean("active"),
                                SituacaoConta.doCodigo(linha.getString("status")), linha.getBoolean("password_reset_required"),
                                linha.getBoolean("mfa_enabled"))))
                .optional()
                .orElse(null);
    }

    @Override
    public List<SetorDisponivel> listarSetoresUsuario(String usuarioId) {
        return banco.sql("""
                select u.id, u.name, s.name as secretariat_name, uu.is_default, u.read_only
                from user_units uu
                inner join units u on u.id = uu.unit_id
                inner join secretariats s on s.id = u.secretariat_id
                where uu.user_id = :usuario::uuid and uu.active and u.active and s.active
                """)
                .param("usuario", usuarioId)
                .query((linha, numero) -> new SetorDisponivel(linha.getString("id"), linha.getString("name"),
                        linha.getString("secretariat_name"), linha.getBoolean("is_default"), linha.getBoolean("read_only")))
                .list();
    }

    @Override
    public boolean trocarSetorSessao(String hashToken, String usuarioId, String setorId) {
        boolean vinculado = banco.sql("""
                select 1 from user_units uu inner join units u on u.id = uu.unit_id
                where uu.user_id = :usuario::uuid and uu.unit_id = :setor::uuid and uu.active and u.active
                limit 1
                """)
                .param("usuario", usuarioId)
                .param("setor", setorId)
                .query(Integer.class)
                .optional()
                .isPresent();
        if (!vinculado) {
            return false;
        }
        int atualizadas = banco.sql("""
                update sessions set current_unit_id = :setor::uuid, last_seen_at = :agora
                where token_hash = :hash and user_id = :usuario::uuid and revoked_at is null
                """)
                .param("setor", setorId)
                .param("agora", Tempo.sql(Tempo.agora()))
                .param("hash", hashToken)
                .param("usuario", usuarioId)
                .update();
        return atualizadas == 1;
    }

    @Override
    public String revogarSessao(String hashToken, Instant revogadaEm) {
        return banco.sql("""
                update sessions set revoked_at = :revogada
                where token_hash = :hash and revoked_at is null
                returning user_id
                """)
                .param("revogada", Tempo.sql(revogadaEm))
                .param("hash", hashToken)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    @Override
    public void alterarSenha(String usuarioId, String hashSenha, String hashTokenAtual, Instant alteradaEm) {
        transacao.executeWithoutResult(estado -> {
            banco.sql("""
                    update users set password_hash = :hash, password_reset_required = false, status = 'ACTIVE', updated_at = :alterada
                    where id = :usuario::uuid
                    """)
                    .param("hash", hashSenha)
                    .param("alterada", Tempo.sql(alteradaEm))
                    .param("usuario", usuarioId)
                    .update();
            banco.sql("""
                    update sessions set revoked_at = :alterada
                    where user_id = :usuario::uuid and token_hash <> :token and revoked_at is null
                    """)
                    .param("alterada", Tempo.sql(alteradaEm))
                    .param("usuario", usuarioId)
                    .param("token", hashTokenAtual)
                    .update();
            inserirEvento(new EventoAutenticacao(usuarioId, TipoEventoAutenticacao.SENHA_ALTERADA, null, null,
                    java.util.Map.of("otherSessionsRevoked", true)));
        });
    }

    @Override
    public void iniciarCadastroMfa(String usuarioId, String segredoCifrado) {
        banco.sql("""
                update users set mfa_secret_encrypted = :segredo, mfa_enabled = false, updated_at = :agora
                where id = :usuario::uuid and type = 'ADMIN'
                """)
                .param("segredo", segredoCifrado)
                .param("agora", Tempo.sql(Tempo.agora()))
                .param("usuario", usuarioId)
                .update();
    }

    @Override
    public ConfiguracaoMfa obterConfiguracaoMfa(String usuarioId) {
        return banco.sql("select mfa_enabled, mfa_secret_encrypted from users where id = :usuario::uuid")
                .param("usuario", usuarioId)
                .query((linha, numero) -> new ConfiguracaoMfa(linha.getBoolean("mfa_enabled"), linha.getString("mfa_secret_encrypted")))
                .optional()
                .orElse(null);
    }

    @Override
    public void ativarMfa(String usuarioId) {
        transacao.executeWithoutResult(estado -> {
            banco.sql("update users set mfa_enabled = true, updated_at = :agora where id = :usuario::uuid and type = 'ADMIN'")
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("usuario", usuarioId)
                    .update();
            inserirEvento(new EventoAutenticacao(usuarioId, TipoEventoAutenticacao.MFA_ATIVADO, null, null, null));
        });
    }

    @Override
    public void registrarEvento(EventoAutenticacao evento) {
        inserirEvento(evento);
    }

    private void inserirEvento(EventoAutenticacao evento) {
        banco.sql("""
                insert into authentication_events (user_id, type, principal, user_agent, metadata)
                values (:usuario::uuid, :tipo::authentication_event_type, :identificacao, :agente, :metadados::jsonb)
                """)
                .param("usuario", evento.usuarioId())
                .param("tipo", evento.tipo().codigo())
                .param("identificacao", evento.identificacao())
                .param("agente", evento.agenteUsuario())
                .param("metadados", evento.metadados() == null ? null : Json.escrever(evento.metadados()))
                .update();
    }
}
