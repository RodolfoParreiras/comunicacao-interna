package br.gov.pmps.comunicacao.documento;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import br.gov.pmps.comunicacao.autenticacao.ServicoCredenciais;
import br.gov.pmps.comunicacao.comum.ArmazenamentoArquivos;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GeradorQrCode;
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
 * Casos de uso documentais. Orquestra o repositório (regras transacionais e persistência), a leitura dos anexos já registrados,
 * a geração de PDF/QR Code e a reautenticação da assinatura. Não conhece HTTP: falhas previstas são {@link FalhaNegocio}.
 */
public class ServicoDocumentos {

    private static final String DIRETORIO_ANEXOS = "document-attachments";
    private static final Duration PERIODO_MAXIMO_RELATORIO = Duration.ofDays(366);

    /** Filtros da listagem já validados; o serviço aplica as regras de cada caixa documental. */
    public record ConsultaDocumentos(String caixa, String busca, String buscaCorpo, String tipoDocumentalId, String setorOrigemId,
            String setorDestinoId, String atencao, Instant dataInicial, Instant dataFinal, int pagina, int tamanhoPagina) {
    }

    private final RepositorioDocumentos repositorio;
    private final ServicoCredenciais credenciais;
    private final ArmazenamentoArquivos arquivos;
    private final String origemWeb;

    public ServicoDocumentos(RepositorioDocumentos repositorio, ServicoCredenciais credenciais, ArmazenamentoArquivos arquivos, String origemWeb) {
        this.repositorio = repositorio;
        this.credenciais = credenciais;
        this.arquivos = arquivos;
        this.origemWeb = origemWeb;
    }

    // ---------------------------------------------------------------- consultas

    public OpcoesDocumento obterOpcoes(Ator ator) {
        return repositorio.obterOpcoes(ator);
    }

    /** O filtro de origem vale nas caixas de entrada; o de destino, nas de saída; o de atenção, só nos recebidos. */
    public PaginaDocumentos listar(ConsultaDocumentos consulta, Ator ator) {
        if (consulta.dataInicial() != null && consulta.dataFinal() != null && consulta.dataInicial().isAfter(consulta.dataFinal())) {
            throw FalhaNegocio.dadosInvalidos("A data inicial não pode ser posterior à data final.");
        }
        String caixa = consulta.caixa();
        boolean filtraOrigem = caixa.equals("inbox") || caixa.equals("signatures") || caixa.equals("all") || caixa.equals("cancelled");
        boolean filtraDestino = caixa.equals("sent") || caixa.equals("drafts") || caixa.equals("cancelled");
        return repositorio.listar(new FiltrosListagem(caixa, consulta.busca(), consulta.buscaCorpo(), consulta.tipoDocumentalId(),
                filtraOrigem ? consulta.setorOrigemId() : null, filtraDestino ? consulta.setorDestinoId() : null,
                caixa.equals("inbox") ? consulta.atencao() : null, consulta.dataInicial(), consulta.dataFinal(), consulta.pagina(),
                consulta.tamanhoPagina()), ator);
    }

    public Painel obterPainel(Ator ator) {
        return repositorio.obterPainel(ator);
    }

    public DetalheDocumento obterPorId(String id, Ator ator) {
        return repositorio.obterPorId(id, ator);
    }

    public RelatorioOperacional obterRelatorio(Instant inicio, Instant fim, Ator ator) {
        if (inicio.isAfter(fim)) {
            throw FalhaNegocio.dadosInvalidos("Período do relatório inválido.");
        }
        if (Duration.between(inicio, fim).compareTo(PERIODO_MAXIMO_RELATORIO) > 0) {
            throw FalhaNegocio.dadosInvalidos("O período máximo do relatório é de 366 dias.");
        }
        return repositorio.obterRelatorioSetor(inicio, fim, ator);
    }

    public ArquivoGerado exportarRelatorio(Instant inicio, Instant fim, String rotuloPeriodo, Ator ator) {
        RelatorioOperacional relatorio = obterRelatorio(inicio, fim, ator);
        return new ArquivoGerado("RELATORIO-OPERACIONAL-" + rotuloPeriodo + ".csv", "text/csv; charset=utf-8",
                new RelatorioOperacionalCsv(relatorio).gerar().getBytes(StandardCharsets.UTF_8));
    }

    // ---------------------------------------------------------------- validação pública

    public ValidacaoAssinatura validarAssinatura(String codigo) {
        ValidacaoAssinatura validacao = repositorio.validarAssinatura(codigo);
        if (validacao == null) {
            throw FalhaNegocio.naoEncontrado("Assinatura não encontrada.");
        }
        return validacao;
    }

    public byte[] qrCodeValidacao(String codigo) {
        ValidacaoAssinatura validacao = validarAssinatura(codigo);
        return GeradorQrCode.png(origemWeb + "/#validar/" + validacao.codigoValidacao(), 180);
    }

    // ---------------------------------------------------------------- arquivos

    /** O PDF oficial existe apenas para documentos enviados e numerados. */
    public ArquivoGerado gerarPdf(String id, Ator ator) {
        DetalheDocumento detalhe = repositorio.obterPorId(id, ator);
        InstituicaoDocumento instituicao = repositorio.obterInstituicaoDocumento(id, ator);
        if (!detalhe.estado().permiteImpressao() || detalhe.numero() == null) {
            throw FalhaNegocio.conflito("O documento somente pode ser impresso depois de enviado e numerado.");
        }
        byte[] brasao = null;
        if (instituicao.arquivoBrasao() != null && !"image/webp".equals(instituicao.tipoBrasao())) {
            brasao = arquivos.ler(null, instituicao.arquivoBrasao());
        }
        RodapeDocumento rodape = repositorio.obterRodapeDocumento(id, ator);
        byte[] pdf = GeradorPdfDocumento.gerar(detalhe, instituicao, rodape, brasao, origemWeb);
        return new ArquivoGerado(NomeArquivoDocumento.pdf(detalhe.id(), detalhe.nomeTipo(), detalhe.numero(), detalhe.siglaOrigem()),
                "application/pdf", pdf);
    }

    /** Brasão registrado no envio do documento; rascunhos usam o brasão vigente. */
    public ArquivoGerado obterBrasao(String id, Ator ator) {
        InstituicaoDocumento instituicao = repositorio.obterInstituicaoDocumento(id, ator);
        byte[] conteudo = instituicao.arquivoBrasao() == null || instituicao.tipoBrasao() == null ? null : arquivos.ler(null, instituicao.arquivoBrasao());
        if (conteudo == null) {
            throw FalhaNegocio.naoEncontrado("Brasão não registrado neste documento.");
        }
        return new ArquivoGerado(instituicao.arquivoBrasao(), instituicao.tipoBrasao(), conteudo);
    }

    /** O acesso ao anexo segue o acesso ao documento, verificado pelo repositório. */
    public ArquivoAnexo baixarAnexo(String id, Ator ator) {
        AnexoArmazenado anexo = repositorio.obterAnexo(id, ator);
        if (!ArmazenamentoArquivos.nomeSimples(anexo.nomeArmazenado())) {
            throw FalhaNegocio.naoEncontrado("Anexo inválido.");
        }
        byte[] conteudo = arquivos.ler(DIRETORIO_ANEXOS, anexo.nomeArmazenado());
        if (conteudo == null) {
            throw new IllegalStateException("Arquivo do anexo não localizado no armazenamento.");
        }
        return new ArquivoAnexo(anexo, conteudo);
    }

    /** Anexo lido do armazenamento, com os metadados registrados no envio. */
    public record ArquivoAnexo(AnexoArmazenado anexo, byte[] conteudo) {
    }

    // ---------------------------------------------------------------- ciclo de vida

    public Identificador criarRascunho(DadosRascunho dados, Ator ator) {
        return repositorio.criarRascunho(dados, ator);
    }

    public void atualizarRascunho(String id, DadosRascunho dados, Ator ator) {
        repositorio.atualizarRascunho(id, dados, ator);
    }

    public Enviado enviar(String id, Ator ator) {
        return repositorio.enviar(id, ator);
    }

    public Cientificado registrarCiencia(String id, Ator ator) {
        return repositorio.registrarCiencia(id, ator);
    }

    public Identificador responder(String id, Ator ator) {
        return repositorio.criarResposta(id, ator);
    }

    public Identificadores solicitarAssinaturas(String id, List<String> setores, Ator ator) {
        return repositorio.solicitarAssinaturas(id, setores, ator);
    }

    public void cancelarSolicitacaoAssinatura(String id, String solicitacaoId, Ator ator) {
        repositorio.cancelarSolicitacaoAssinatura(id, solicitacaoId, ator);
    }

    /** O cancelamento é irreversível e exige reautenticação pela senha. */
    public void cancelar(String id, String motivo, String senha, String agenteUsuario, Ator ator) {
        credenciais.confirmarIdentidade(ator.usuarioId(), senha, agenteUsuario, "document.cancel");
        repositorio.cancelar(id, motivo, ator);
    }

    /** A assinatura exige reautenticação pela senha antes de vincular o conteúdo ao assinante. */
    public Assinado assinar(String id, String senha, String agenteUsuario, Ator ator) {
        credenciais.confirmarIdentidade(ator.usuarioId(), senha, agenteUsuario, "document.sign");
        return repositorio.assinar(id, ator);
    }
}
