package br.gov.pmps.comunicacao.documento;

import java.time.Instant;
import java.util.List;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AnexoArmazenado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Assinado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Cientificado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DadosRascunho;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Enviado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.FiltrosListagem;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificador;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificadores;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.OpcoesDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PaginaDocumentos;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Painel;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RelatorioOperacional;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.ValidacaoAssinatura;

/**
 * Operações documentais. Toda leitura e mutação considera o usuário e o setor ativo do ator;
 * falhas de regra são lançadas como {@link br.gov.pmps.comunicacao.comum.FalhaNegocio} com mensagem pública.
 */
public interface RepositorioDocumentos {

    OpcoesDocumento obterOpcoes(Ator ator);

    Identificador criarRascunho(DadosRascunho dados, Ator ator);

    void atualizarRascunho(String id, DadosRascunho dados, Ator ator);

    Enviado enviar(String id, Ator ator);

    Assinado assinar(String id, Ator ator);

    Identificadores solicitarAssinaturas(String id, List<String> setores, Ator ator);

    void cancelarSolicitacaoAssinatura(String id, String solicitacaoId, Ator ator);

    /** Cancela um documento enviado pelo setor ativo, sem apagá-lo. */
    void cancelar(String id, String motivo, Ator ator);

    Cientificado registrarCiencia(String id, Ator ator);

    Identificador criarResposta(String id, Ator ator);

    AnexoArmazenado obterAnexo(String id, Ator ator);

    ValidacaoAssinatura validarAssinatura(String codigo);

    PaginaDocumentos listar(FiltrosListagem filtros, Ator ator);

    DetalheDocumento obterPorId(String id, Ator ator);

    Painel obterPainel(Ator ator);

    RelatorioOperacional obterRelatorioSetor(Instant inicio, Instant fim, Ator ator);

    InstituicaoDocumento obterInstituicaoDocumento(String id, Ator ator);

    /** Rodapé (endereço e telefone) do documento: o congelado no envio ou, se ausente, o vigente da secretaria de origem. */
    RodapeDocumento obterRodapeDocumento(String id, Ator ator);
}
