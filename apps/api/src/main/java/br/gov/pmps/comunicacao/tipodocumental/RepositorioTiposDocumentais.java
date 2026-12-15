package br.gov.pmps.comunicacao.tipodocumental;

import java.util.List;
import java.util.Map;

import br.gov.pmps.comunicacao.comum.Ator;

/** Cadastro dos tipos documentais; as alterações são auditadas. */
public interface RepositorioTiposDocumentais {

    List<TipoDocumental> listar();

    /** Cria o tipo (o identificador recebido é ignorado) e devolve {@code {id}}. */
    Map<String, String> criar(TipoDocumental dados, Ator ator);

    void atualizar(String id, TipoDocumental dados, Ator ator);
}
