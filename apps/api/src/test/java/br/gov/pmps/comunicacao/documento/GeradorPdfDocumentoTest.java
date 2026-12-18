package br.gov.pmps.comunicacao.documento;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinaturaRegistrada;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Destinatario;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.VisaoUsuario;

class GeradorPdfDocumentoTest {

    private static final InstituicaoDocumento INSTITUICAO = InstituicaoDocumento.padrao();
    static final RodapeDocumento RODAPE = new RodapeDocumento("Rua Direita, 100 - Centro - Paraíba do Sul/RJ - CEP 25850-000", "(24) 2263-0000");
    private static final VisaoUsuario VISAO = new VisaoUsuario(false, false, false, false, false, false);

    static DetalheDocumento detalhe(String conteudo, List<AssinaturaRegistrada> assinaturas, boolean enviarTodos, List<Destinatario> destinatarios) {
        Instant data = Instant.parse("2026-08-28T12:00:00Z");
        return new DetalheDocumento(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "1/2026", "Solicitação de providências", conteudo, 1,
                "SENT", "INTERNAL", null, enviarTodos, UUID.randomUUID().toString(), "Setor de Homologação", "Secretaria de Tecnologia", "STI",
                UUID.randomUUID().toString(), "Rodolfo Souza da Silva Parreiras", "Analista de Sistemas", "Memorando", data, data, destinatarios,
                assinaturas, List.of(), List.of(), false, List.of(), null, List.of(), VISAO, null, null);
    }

    private static Destinatario destinatario(String setor) {
        return new Destinatario(UUID.randomUUID().toString(), setor, "Secretaria", null, null);
    }

    @Test
    void converteTextoSimplesDoEditorEmConteudoDoDocumento() {
        assertThat(ConversorConteudoPdf.blocos("Conteúdo digitado sem parágrafo.").get(0).trechos().get(0).texto())
                .isEqualTo("Conteúdo digitado sem parágrafo.");
    }

    @Test
    void converteORecuoDoParagrafoEmPontosPeloTamanhoDaFonte() {
        var blocos = ConversorConteudoPdf.blocos("<p>Sem recuo</p><p style=\"margin-left:4em\">Dois níveis</p><blockquote style=\"margin-left:2em\">Citação</blockquote>");
        assertThat(blocos.get(0).recuo()).isZero();
        assertThat(blocos.get(1).recuo()).isEqualTo(42f);
        assertThat(blocos.get(2).recuo()).isEqualTo(39f);
    }

    @Test
    void geraPdfComConteudoFormatadoElaboradorEValidacao() {
        AssinaturaRegistrada assinatura = new AssinaturaRegistrada("Adriani Pedroso", "Subsecretário de Ciência e Tecnologia",
                "Subsecretaria de Ciência e Tecnologia", "ABCDEF1234567890", Instant.parse("2026-08-28T12:30:00Z"), true);
        byte[] pdf = GeradorPdfDocumento.gerar(detalhe("<p style=\"text-align:justify\">Solicitamos <strong>providências administrativas</strong> "
                + "para atendimento da demanda.</p><ul><li>Item prioritário</li></ul>", List.of(assinatura), false, List.of(destinatario("Gabinete"))),
                INSTITUICAO, RODAPE, null, "http://localhost:8888");

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(2_000);
    }

    @Test
    void paginaBlocosCompletosSemQuebrarOInicioDaSegundaPagina() throws Exception {
        String paragrafos = IntStream.rangeClosed(1, 45)
                .mapToObj(indice -> "<p>Parágrafo institucional " + indice + ": conteúdo mantido como bloco completo durante a paginação do documento oficial.</p>")
                .collect(Collectors.joining());
        byte[] pdf = GeradorPdfDocumento.gerar(detalhe(paragrafos, List.of(), false, List.of(destinatario("Destino"))), INSTITUICAO, RODAPE, null,
                "http://localhost:8888");
        try (PdfReader leitor = new PdfReader(pdf)) {
            assertThat(leitor.getNumberOfPages()).isGreaterThan(1);
        }
    }

    @Test
    void imprimeEnderecoETelefoneNoRodapeDeTodasAsPaginas() throws Exception {
        String paragrafos = IntStream.rangeClosed(1, 45)
                .mapToObj(indice -> "<p>Parágrafo " + indice + " do documento com rodapé institucional em todas as páginas.</p>")
                .collect(Collectors.joining());
        byte[] pdf = GeradorPdfDocumento.gerar(detalhe(paragrafos, List.of(), false, List.of(destinatario("Destino"))), INSTITUICAO, RODAPE, null,
                "http://localhost:8888");
        try (PdfReader leitor = new PdfReader(pdf)) {
            PdfTextExtractor extrator = new PdfTextExtractor(leitor);
            for (int pagina = 1; pagina <= leitor.getNumberOfPages(); pagina++) {
                String texto = extrator.getTextFromPage(pagina);
                assertThat(texto).contains("Rua Direita, 100 - Centro - Paraíba do Sul/RJ - CEP 25850-000", "Telefone: (24) 2263-0000",
                        "Página " + pagina + " de " + leitor.getNumberOfPages());
            }
        }
    }

    @Test
    void imprimeOEstadoNoCabecalhoDeTodasAsPaginasSemOSetor() throws Exception {
        String paragrafos = IntStream.rangeClosed(1, 45).mapToObj(indice -> "<p>Parágrafo " + indice + " do documento.</p>").collect(Collectors.joining());
        byte[] pdf = GeradorPdfDocumento.gerar(detalhe(paragrafos, List.of(), false, List.of(destinatario("Destino"))), INSTITUICAO, RODAPE, null,
                "http://localhost:8888");
        try (PdfReader leitor = new PdfReader(pdf)) {
            PdfTextExtractor extrator = new PdfTextExtractor(leitor);
            assertThat(leitor.getNumberOfPages()).isGreaterThan(1);
            for (int pagina = 1; pagina <= leitor.getNumberOfPages(); pagina++) {
                assertThat(extrator.getTextFromPage(pagina)).contains("ESTADO DO RIO DE JANEIRO", "PREFEITURA MUNICIPAL DE PARAÍBA DO SUL")
                        .doesNotContain("SETOR DE HOMOLOGAÇÃO");
            }
        }
    }

    @Test
    void mantemAValidacaoDeAutenticidadeSomenteNoPeDaUltimaPagina() throws Exception {
        AssinaturaRegistrada assinatura = new AssinaturaRegistrada("Adriani Pedroso", "Subsecretário", "Subsecretaria", "ABCDEF1234567890",
                Instant.parse("2026-08-28T12:30:00Z"), true);
        for (int quantidade : new int[] { 1, 20, 30, 38, 45 }) {
            String paragrafos = IntStream.rangeClosed(1, quantidade).mapToObj(indice -> "<p>Parágrafo " + indice + " do documento.</p>")
                    .collect(Collectors.joining());
            byte[] pdf = GeradorPdfDocumento.gerar(detalhe(paragrafos, List.of(assinatura), false, List.of(destinatario("Destino"))), INSTITUICAO, RODAPE,
                    null, "http://localhost:8888");
            try (PdfReader leitor = new PdfReader(pdf)) {
                PdfTextExtractor extrator = new PdfTextExtractor(leitor);
                int ultima = leitor.getNumberOfPages();
                assertThat(extrator.getTextFromPage(ultima)).contains("Código de autenticidade: ABCDEF1234567890");
                for (int pagina = 1; pagina < ultima; pagina++) {
                    assertThat(extrator.getTextFromPage(pagina)).doesNotContain("Código de autenticidade");
                }
            }
        }
    }

    @Test
    void marcaODocumentoCanceladoComMotivoEMarcaDaguaEmTodasAsPaginas() throws Exception {
        String paragrafos = IntStream.rangeClosed(1, 45).mapToObj(indice -> "<p>Parágrafo " + indice + " do documento cancelado.</p>")
                .collect(Collectors.joining());
        DetalheDocumento base = detalhe(paragrafos, List.of(), false, List.of(destinatario("Destino")));
        DetalheDocumento cancelado = new DetalheDocumento(base.id(), base.tipoDocumentalId(), base.numero(), base.assunto(), base.conteudo(),
                base.versao(), "CANCELLED", base.nivelAcesso(), base.prazo(), base.enviarTodos(), base.setorOrigemId(), base.nomeSetorOrigem(),
                base.nomeSecretariaOrigem(), base.siglaOrigem(), base.elaboradorId(), base.nomeElaborador(), base.cargoElaborador(), base.nomeTipo(),
                base.enviadoEm(), base.atualizadoEm(), base.destinatarios(), base.assinaturas(), base.anexos(), base.ciencias(), false, base.respostas(),
                null, base.solicitacoesAssinatura(), VISAO, null,
                new ModelosDocumento.Cancelamento(Instant.parse("2026-12-17T15:00:00Z"), "Rodolfo Parreiras", "Memorando enviado apenas para teste."));
        byte[] pdf = GeradorPdfDocumento.gerar(cancelado, INSTITUICAO, RODAPE, null, "http://localhost:8888");
        try (PdfReader leitor = new PdfReader(pdf)) {
            PdfTextExtractor extrator = new PdfTextExtractor(leitor);
            assertThat(extrator.getTextFromPage(1)).contains("DOCUMENTO CANCELADO em", "por Rodolfo Parreiras", "Motivo: Memorando enviado apenas para teste.");
            assertThat(leitor.getNumberOfPages()).isGreaterThan(1);
            for (int pagina = 1; pagina <= leitor.getNumberOfPages(); pagina++) {
                assertThat(extrator.getTextFromPage(pagina)).contains("CANCELADO");
            }
        }
    }

    @Test
    void usaEnderecoETelefoneDaPrefeituraQuandoASecretariaNaoTemCadastro() {
        RodapeDocumento.Endereco prefeitura = new RodapeDocumento.Endereco("Praça Garcia", "25", null, "Centro", "25850000");
        RodapeDocumento semCadastro = RodapeDocumento.compor(new RodapeDocumento.Endereco(null, null, null, null, null), null, prefeitura,
                "(24) 2263-1000", "Paraíba do Sul", "RJ");
        assertThat(semCadastro).isEqualTo(new RodapeDocumento("Praça Garcia, 25 - Centro - Paraíba do Sul/RJ - CEP 25850-000", "(24) 2263-1000"));

        RodapeDocumento proprio = RodapeDocumento.compor(new RodapeDocumento.Endereco("Rua Direita", "100", "Sala 2", "Centro", "25850-001"),
                "(24) 2263-2000", prefeitura, "(24) 2263-1000", "Paraíba do Sul", "RJ");
        assertThat(proprio).isEqualTo(new RodapeDocumento("Rua Direita, 100, Sala 2 - Centro - Paraíba do Sul/RJ - CEP 25850-001", "(24) 2263-2000"));

        // Telefone recai na prefeitura de forma independente do endereço.
        assertThat(RodapeDocumento.compor(new RodapeDocumento.Endereco("Rua Direita", "100", null, "Centro", null), null, prefeitura,
                "(24) 2263-1000", "Paraíba do Sul", "RJ")).isEqualTo(new RodapeDocumento("Rua Direita, 100 - Centro - Paraíba do Sul/RJ", "(24) 2263-1000"));
        // Sem prefeitura configurada, o rodapé fica só com a paginação.
        assertThat(RodapeDocumento.compor(null, null, null, null, null, null).vazio()).isTrue();
    }

    @Test
    void listaCadaSetorApenasPeloNomeQuandoODocumentoEEnviadoParaTodosOsSetores() {
        assertThat(GeradorPdfDocumento.rotuloDestinatarios(detalhe("<p>x</p>", List.of(), true, List.of(destinatario("Gabinete"), destinatario("Compras")))))
                .isEqualTo("Gabinete; Compras");
        assertThat(GeradorPdfDocumento.rotuloDestinatarios(detalhe("<p>x</p>", List.of(), true, List.of())))
                .isEqualTo("Todos os setores ativos, exceto o setor de origem");
    }

    @Test
    void formaONomeSeguroDoPdfComTipoNumeracaoAnoESigla() {
        assertThat(NomeArquivoDocumento.pdf(UUID.randomUUID().toString(), "Memorando", "2/2026", "HML")).isEqualTo("MEMORANDO-2-2026-HML.pdf");
        assertThat(NomeArquivoDocumento.pdf("abc", "Ofício", null, null)).isEqualTo("OFICIO-RASCUNHO-abc-SETOR.pdf");
        assertThat(NomeArquivoDocumento.asciiAnexo("Relatório final.pdf")).isEqualTo("Relatorio-final.pdf");
    }
}
