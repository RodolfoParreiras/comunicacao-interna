package br.gov.pmps.comunicacao.tipodocumental;

import java.util.List;
import java.util.Map;

import br.gov.pmps.comunicacao.comum.Ator;

/** Casos de uso do cadastro de tipos documentais; a numeração é sempre reservada pelo envio do documento. */
public class ServicoTiposDocumentais {

    private final RepositorioTiposDocumentais repositorio;

    public ServicoTiposDocumentais(RepositorioTiposDocumentais repositorio) {
        this.repositorio = repositorio;
    }

    public List<TipoDocumental> listar() {
        return repositorio.listar();
    }

    public Map<String, String> criar(TipoDocumental dados, Ator ator) {
        return repositorio.criar(dados, ator);
    }

    public void atualizar(String id, TipoDocumental dados, Ator ator) {
        repositorio.atualizar(id, dados, ator);
    }
}
