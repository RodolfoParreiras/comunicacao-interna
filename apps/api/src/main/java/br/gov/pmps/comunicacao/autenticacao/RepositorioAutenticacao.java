package br.gov.pmps.comunicacao.autenticacao;

import java.time.Instant;
import java.util.List;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.ConfiguracaoMfa;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.NovaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SetorDisponivel;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioAutenticacao;

/** Persistência de contas, sessões, MFA e eventos de autenticação. */
public interface RepositorioAutenticacao {

    UsuarioAutenticacao buscarUsuarioPorLogin(String login);

    boolean verificarSenhaUsuario(String usuarioId, String senha);

    String buscarSetorPadrao(String usuarioId);

    void criarSessao(NovaSessao sessao);

    SessaoAutenticada buscarSessao(String hashToken, Instant agora);

    List<SetorDisponivel> listarSetoresUsuario(String usuarioId);

    boolean trocarSetorSessao(String hashToken, String usuarioId, String setorId);

    /** Revoga a sessão e devolve o identificador do usuário, ou null se a sessão não estava ativa. */
    String revogarSessao(String hashToken, Instant revogadaEm);

    void alterarSenha(String usuarioId, String hashSenha, String hashTokenAtual, Instant alteradaEm);

    void iniciarCadastroMfa(String usuarioId, String segredoCifrado);

    ConfiguracaoMfa obterConfiguracaoMfa(String usuarioId);

    void ativarMfa(String usuarioId);

    void registrarEvento(EventoAutenticacao evento);
}
