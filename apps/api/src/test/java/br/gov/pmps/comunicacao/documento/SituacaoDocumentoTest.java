package br.gov.pmps.comunicacao.documento;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import br.gov.pmps.comunicacao.documento.SituacaoDocumento.Indicadores;
import br.gov.pmps.comunicacao.tipodocumental.EscopoNumeracao;

class SituacaoDocumentoTest {

    private static final Instant AGORA = Instant.parse("2026-10-07T12:00:00Z");
    private static final Instant ONTEM = Instant.parse("2026-10-06T12:00:00Z");

    private static String situacao(String status, Instant prazo, boolean destinatario, boolean visto, boolean ciente, boolean assinado,
            boolean pendentes, boolean solicitado) {
        return SituacaoDocumento.calcular(new Indicadores(status, prazo, destinatario, visto, ciente, assinado, pendentes, solicitado), AGORA);
    }

    @Test
    void classificaDocumentosRecebidosPeloSetor() {
        assertThat(situacao("SENT", null, true, false, false, true, false, false)).isEqualTo("UNREAD");
        assertThat(situacao("SENT", null, true, true, false, true, false, false)).isEqualTo("ACKNOWLEDGEMENT_PENDING");
        assertThat(situacao("SENT", null, true, true, true, true, false, false)).isEqualTo("ACKNOWLEDGED");
        assertThat(situacao("SENT", ONTEM, true, false, false, true, false, false)).isEqualTo("OVERDUE");
        assertThat(situacao("SENT", ONTEM, true, true, true, true, false, false)).isEqualTo("ACKNOWLEDGED");
    }

    @Test
    void classificaDocumentoCanceladoAntesDeQualquerIndicador() {
        assertThat(situacao("CANCELLED", ONTEM, true, false, false, true, false, false)).isEqualTo("CANCELLED");
        assertThat(situacao("CANCELLED", null, false, true, true, true, false, false)).isEqualTo("CANCELLED");
    }

    @Test
    void classificaEnviadosERascunhos() {
        assertThat(situacao("SENT", null, false, true, false, true, false, false)).isEqualTo("SENT");
        assertThat(situacao("DRAFT", null, false, true, false, false, false, false)).isEqualTo("DRAFT");
        assertThat(situacao("DRAFT", null, false, true, false, true, false, false)).isEqualTo("SIGNED");
        assertThat(situacao("DRAFT", null, false, true, false, true, true, false)).isEqualTo("AWAITING_SIGNATURES");
        assertThat(situacao("DRAFT", null, false, true, false, true, true, true)).isEqualTo("SIGNATURE_REQUESTED");
    }

    @Test
    void contabilizaVisualizacoesSomenteForaDoSetorDeOrigem() {
        String setor = "f6d08662-808a-40e9-8990-ff38fc28a85e";
        String outro = "8c38d737-d613-4f43-8cdb-6098b499fefc";
        assertThat(SituacaoDocumento.registraVisualizacao("SENT", setor, setor)).isFalse();
        assertThat(SituacaoDocumento.registraVisualizacao("SENT", setor, outro)).isTrue();
        assertThat(SituacaoDocumento.registraVisualizacao("DRAFT", setor, outro)).isFalse();
    }

    @Test
    void controlaAsOperacoesPeloEstadoDoDocumento() {
        DocumentoEstado rascunho = DocumentoEstado.doCodigo("DRAFT");
        assertThat(rascunho.permiteEdicao()).isTrue();
        assertThat(rascunho.permiteAssinatura()).isTrue();
        assertThat(rascunho.permiteImpressao()).isFalse();
        assertThat(rascunho.enviar()).isSameAs(DocumentoEstadoEnviado.getInstance());

        DocumentoEstado enviado = DocumentoEstado.doCodigo("SENT");
        assertThat(enviado.permiteAssinatura()).isFalse();
        assertThat(enviado.permiteImpressao()).isTrue();
        assertThat(enviado.enviar()).isSameAs(enviado);

        assertThat(enviado.permiteCancelamento()).isTrue();
        assertThat(rascunho.permiteCancelamento()).isFalse();

        // O cancelado continua consultável e imprimível (com a marca de cancelamento), mas não volta a circular.
        DocumentoEstado cancelado = DocumentoEstado.doCodigo("CANCELLED");
        assertThat(cancelado.cancelado()).isTrue();
        assertThat(cancelado.permiteImpressao()).isTrue();
        assertThat(cancelado.permiteCancelamento()).isFalse();
        assertThat(cancelado.recebidoPelosDestinatarios()).isFalse();
        assertThat(cancelado.permiteEdicao()).isFalse();
        assertThat(DocumentoEstado.doCodigo("ARCHIVED").permiteEdicao()).isFalse();
    }

    @Test
    void defineAChaveEOFormatoDaNumeracaoPeloEscopo() {
        assertThat(EscopoNumeracao.doCodigo("GLOBAL").chave("setor", "secretaria")).isEqualTo("GLOBAL");
        assertThat(EscopoNumeracao.doCodigo("SECRETARIAT").chave("setor", "secretaria")).isEqualTo("secretaria");
        assertThat(EscopoNumeracao.doCodigo("UNIT").chave("setor", "secretaria")).isEqualTo("setor");
        assertThat(EscopoNumeracao.formatar(7, true, 2026)).isEqualTo("7/2026");
        assertThat(EscopoNumeracao.formatar(7, false, 0)).isEqualTo("7");
    }

    @Test
    void geraSiglaDeOrigemQuandoOSetorNaoTemSigla() {
        assertThat(RepositorioDocumentosJdbc.siglaOrigem(" hml ", "Setor de Homologação")).isEqualTo("HML");
        assertThat(RepositorioDocumentosJdbc.siglaOrigem(null, "Setor de Tecnologia da Informação")).isEqualTo("STI");
        assertThat(RepositorioDocumentosJdbc.siglaOrigem(null, "TI")).isEqualTo("SETOR");
    }

    @Test
    void compoeAsCaixasDocumentaisPorEstrategia() {
        assertThat(CaixaDocumental.doCodigo("inbox").colunaData()).isEqualTo("d.sent_at");
        assertThat(CaixaDocumental.doCodigo("drafts").colunaData()).isEqualTo("d.updated_at");
        String todas = CaixaDocumental.doCodigo("all").condicao();
        for (String caixa : new String[] { "inbox", "sent", "drafts", "signatures" }) {
            assertThat(todas).contains(CaixaDocumental.doCodigo(caixa).condicao());
        }
    }
}
