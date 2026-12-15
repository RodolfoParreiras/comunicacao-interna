package br.gov.pmps.comunicacao.autorizacao;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.TipoEventoAutenticacao;
import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.comum.Mapas;

/** Exige a permissão (ou uma das permissões aceitas) dentro do setor ativo da sessão; a negação é registrada como evento de autenticação. */
public class VerificadorPermissaoSetor extends VerificadorAcesso {

    private final RepositorioAutenticacao autenticacao;
    private final RepositorioAutorizacao autorizacao;

    public VerificadorPermissaoSetor(RepositorioAutenticacao autenticacao, RepositorioAutorizacao autorizacao) {
        this.autenticacao = autenticacao;
        this.autorizacao = autorizacao;
    }

    @Override
    protected void avaliar(ContextoAcesso contexto) {
        SessaoAutenticada sessao = contexto.getSessao();
        if (sessao.setorAtualId() == null
                || contexto.getPermissoes().stream().noneMatch(autorizacao.listarPermissoes(sessao.usuario().id(), sessao.setorAtualId())::contains)) {
            autenticacao.registrarEvento(EventoAutenticacao.de(sessao.usuario().id(), TipoEventoAutenticacao.ACESSO_NEGADO,
                    Mapas.de("permission", contexto.getPermissao())));
            throw ErroHttp.proibido("Você não possui permissão para esta operação.");
        }
    }
}
