package br.gov.pmps.comunicacao.autorizacao;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao;
import br.gov.pmps.comunicacao.comum.ErroHttp;

/** Exige sessão válida, não revogada, não expirada e de conta ativa. */
public class VerificadorSessao extends VerificadorAcesso {

    private final ServicoSessao sessoes;

    public VerificadorSessao(ServicoSessao sessoes) {
        this.sessoes = sessoes;
    }

    @Override
    protected void avaliar(ContextoAcesso contexto) {
        SessaoAutenticada sessao = sessoes.obterSessao(contexto.getToken());
        if (sessao == null) {
            throw new ErroHttp(401, "Autenticação necessária.");
        }
        contexto.setSessao(sessao);
    }
}
