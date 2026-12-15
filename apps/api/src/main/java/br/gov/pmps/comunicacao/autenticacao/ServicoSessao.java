package br.gov.pmps.comunicacao.autenticacao;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.NovaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.RespostaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioAutenticacao;
import br.gov.pmps.comunicacao.autorizacao.RepositorioAutorizacao;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.comum.Textos;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimento;

/** Login, consulta, troca de setor e encerramento de sessões opacas. */
public class ServicoSessao {

    /** Resultado do login: sessão criada, segundo fator pendente ou falha genérica. */
    public sealed interface ResultadoLogin permits LoginConcluido, SegundoFatorNecessario, LoginRecusado, CodigoMfaInvalido {
    }

    public record LoginConcluido(String token, SessaoAutenticada sessao) implements ResultadoLogin {
    }

    public record SegundoFatorNecessario() implements ResultadoLogin {
    }

    /** Senha correta, mas código do segundo fator inválido ou expirado (a senha já foi confirmada na etapa anterior). */
    public record CodigoMfaInvalido() implements ResultadoLogin {
    }

    public record LoginRecusado() implements ResultadoLogin {
    }

    private final RepositorioAutenticacao repositorio;
    private final RepositorioAutorizacao autorizacao;
    private final CodificadorSenha codificador;
    private final Ambiente ambiente;
    private final RepositorioConsentimento consentimento;

    public ServicoSessao(RepositorioAutenticacao repositorio, RepositorioAutorizacao autorizacao, CodificadorSenha codificador, Ambiente ambiente,
            RepositorioConsentimento consentimento) {
        this.repositorio = repositorio;
        this.autorizacao = autorizacao;
        this.codificador = codificador;
        this.ambiente = ambiente;
        this.consentimento = consentimento;
    }

    public ResultadoLogin entrar(String login, String senha, String agenteUsuario, String codigoMfa) {
        String identificacao = Textos.aparar(login).toLowerCase(Locale.ROOT);
        UsuarioAutenticacao usuario = repositorio.buscarUsuarioPorLogin(identificacao);
        boolean senhaValida = codificador.verificar(usuario == null ? null : usuario.hashSenha(), senha);

        if (usuario == null || !senhaValida || usuario.situacao() != SituacaoConta.ATIVA || !usuario.ativo()) {
            String motivo = usuario == null || !senhaValida ? "INVALID_CREDENTIALS" : "ACCOUNT_UNAVAILABLE";
            repositorio.registrarEvento(new EventoAutenticacao(usuario == null ? null : usuario.id(), TipoEventoAutenticacao.LOGIN_FALHA,
                    identificacao, agenteUsuario, Mapas.de("reason", motivo)));
            return new LoginRecusado();
        }

        if (usuario.tipo() == TipoUsuario.ADMINISTRADOR && usuario.mfaAtivo()) {
            if (codigoMfa == null) {
                return new SegundoFatorNecessario();
            }
            boolean codigoValido = usuario.segredoMfaCifrado() != null && AutenticacaoDoisFatores.verificarTotp(
                    AutenticacaoDoisFatores.decifrarSegredo(usuario.segredoMfaCifrado(), ambiente.mfaEncryptionSecret()), codigoMfa, System.currentTimeMillis());
            if (!codigoValido) {
                repositorio.registrarEvento(new EventoAutenticacao(usuario.id(), TipoEventoAutenticacao.LOGIN_FALHA, identificacao, agenteUsuario,
                        Mapas.de("reason", "INVALID_MFA")));
                return new CodigoMfaInvalido();
            }
        }

        String token = TokenSessao.gerar();
        Instant expiraEm = Tempo.agora().plus(Duration.ofHours(ambiente.sessionTtlHours()));
        String setorAtualId = repositorio.buscarSetorPadrao(usuario.id());
        repositorio.criarSessao(new NovaSessao(usuario.id(), TokenSessao.hash(token), expiraEm, setorAtualId, agenteUsuario));
        repositorio.registrarEvento(new EventoAutenticacao(usuario.id(), TipoEventoAutenticacao.LOGIN_SUCESSO, identificacao, agenteUsuario, null));
        return new LoginConcluido(token, new SessaoAutenticada("new", expiraEm, setorAtualId, usuario.paraSessao()));
    }

    public SessaoAutenticada obterSessao(String token) {
        if (token == null) {
            return null;
        }
        return repositorio.buscarSessao(TokenSessao.hash(token), Tempo.agora());
    }

    public void sair(String token, String agenteUsuario) {
        if (token == null) {
            return;
        }
        String usuarioId = repositorio.revogarSessao(TokenSessao.hash(token), Tempo.agora());
        if (usuarioId != null) {
            repositorio.registrarEvento(new EventoAutenticacao(usuarioId, TipoEventoAutenticacao.SAIDA, null, agenteUsuario, null));
        }
    }

    /** Sessão válida para o token informado; ausente ou expirada resulta em falha de autenticação. */
    public SessaoAutenticada exigirSessao(String token) {
        SessaoAutenticada sessao = obterSessao(token);
        if (sessao == null) {
            throw FalhaNegocio.naoAutenticado("Autenticação necessária.");
        }
        return sessao;
    }

    /** Dados públicos da sessão: usuário, setores autorizados e permissões no setor atual. */
    public RespostaSessao descrever(SessaoAutenticada sessao) {
        List<String> permissoes = sessao.setorAtualId() == null ? List.of() : autorizacao.listarPermissoes(sessao.usuario().id(), sessao.setorAtualId());
        return new RespostaSessao(sessao.usuario(), sessao.setorAtualId(), repositorio.listarSetoresUsuario(sessao.usuario().id()), permissoes, sessao.expiraEm(),
                consentimento.termoPendente(sessao.usuario().id()));
    }

    /** Troca o setor ativo da sessão e devolve as permissões nele; vínculo inexistente é auditado e recusado. */
    public List<String> trocarSetor(String token, String setorId) {
        SessaoAutenticada sessao = exigirSessao(token);
        String usuarioId = sessao.usuario().id();
        if (!repositorio.trocarSetorSessao(TokenSessao.hash(token), usuarioId, setorId)) {
            repositorio.registrarEvento(EventoAutenticacao.de(usuarioId, TipoEventoAutenticacao.ACESSO_NEGADO,
                    Mapas.de("action", "UNIT_SWITCH", "unitId", setorId)));
            throw FalhaNegocio.acessoNegado("Vínculo com o setor não autorizado.");
        }
        return autorizacao.listarPermissoes(usuarioId, setorId);
    }
}
