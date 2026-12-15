package br.gov.pmps.comunicacao.autorizacao;

import org.springframework.web.util.WebUtils;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimento;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Ponto único de autorização das rotas protegidas. Monta a cadeia sessão → troca de senha → aceite do termo de
 * consentimento vigente → MFA do administrador → permissão no setor ativo, negando por padrão.
 */
public class ControleAcesso {

    private final Ambiente ambiente;
    private final VerificadorAcesso cadeia;
    private final VerificadorAcesso cadeiaConsentimento;

    public ControleAcesso(Ambiente ambiente, ServicoSessao sessoes, RepositorioAutenticacao autenticacao, RepositorioAutorizacao autorizacao,
            RepositorioConsentimento consentimento) {
        this.ambiente = ambiente;
        this.cadeia = new VerificadorSessao(sessoes);
        this.cadeia.encadear(new VerificadorTrocaSenha())
                .encadear(new VerificadorTermoConsentimento(consentimento))
                .encadear(new VerificadorMfaAdministrador(autenticacao))
                .encadear(new VerificadorPermissaoSetor(autenticacao, autorizacao));
        this.cadeiaConsentimento = new VerificadorSessao(sessoes);
        this.cadeiaConsentimento.encadear(new VerificadorTrocaSenha());
    }

    /** Sessão válida e sem troca de senha pendente: suficiente apenas para aceitar o termo de consentimento. */
    public SessaoAutenticada exigirSessaoParaConsentimento(HttpServletRequest requisicao) {
        ContextoAcesso contexto = new ContextoAcesso(tokenDaRequisicao(requisicao));
        cadeiaConsentimento.verificar(contexto);
        return contexto.getSessao();
    }

    public SessaoAutenticada exigirPermissao(HttpServletRequest requisicao, String permissao) {
        ContextoAcesso contexto = new ContextoAcesso(tokenDaRequisicao(requisicao), permissao);
        cadeia.verificar(contexto);
        return contexto.getSessao();
    }

    /** Autoriza quem possuir ao menos uma das permissões informadas no setor ativo. */
    public SessaoAutenticada exigirAlgumaPermissao(HttpServletRequest requisicao, String... permissoes) {
        ContextoAcesso contexto = new ContextoAcesso(tokenDaRequisicao(requisicao), permissoes);
        cadeia.verificar(contexto);
        return contexto.getSessao();
    }

    /** Autoriza e devolve o ator (usuário e setor ativo) da operação. */
    public Ator exigirAtor(HttpServletRequest requisicao, String permissao) {
        SessaoAutenticada sessao = exigirPermissao(requisicao, permissao);
        return new Ator(sessao.usuario().id(), sessao.setorAtualId());
    }

    public String tokenDaRequisicao(HttpServletRequest requisicao) {
        Cookie cookie = WebUtils.getCookie(requisicao, ambiente.sessionCookieName());
        return cookie == null ? null : cookie.getValue();
    }

    /** Mutações exigem o cabeçalho Origin igual à origem oficial da aplicação. */
    public void exigirOrigem(HttpServletRequest requisicao) {
        if (!ambiente.webOrigin().equals(requisicao.getHeader("Origin"))) {
            throw ErroHttp.proibido("Origem não autorizada.");
        }
    }
}
