package br.gov.pmps.comunicacao.autorizacao;

import java.util.List;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;

/** Dados que percorrem a cadeia de verificação de acesso. */
public class ContextoAcesso {

    private final String token;
    private final List<String> permissoes;
    private SessaoAutenticada sessao;

    /** Basta possuir uma das permissões informadas. */
    public ContextoAcesso(String token, String... permissoes) {
        this.token = token;
        this.permissoes = List.of(permissoes);
    }

    public String getToken() {
        return token;
    }

    public List<String> getPermissoes() {
        return permissoes;
    }

    /** Descrição usada nos eventos de acesso negado. */
    public String getPermissao() {
        return String.join("|", permissoes);
    }

    public SessaoAutenticada getSessao() {
        return sessao;
    }

    public void setSessao(SessaoAutenticada sessao) {
        this.sessao = sessao;
    }
}
