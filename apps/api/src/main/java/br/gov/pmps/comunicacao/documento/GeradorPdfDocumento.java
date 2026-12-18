package br.gov.pmps.comunicacao.documento;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfGState;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfStamper;
import org.openpdf.text.pdf.PdfWriter;

import br.gov.pmps.comunicacao.comum.GeradorQrCode;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.documento.ConversorConteudoPdf.Bloco;
import br.gov.pmps.comunicacao.documento.ConversorConteudoPdf.Trecho;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinaturaRegistrada;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;

/**
 * PDF oficial em A4: cabeçalho institucional (Estado, instituição, secretaria e setor) com brasão em todas as páginas,
 * identificação, destinatários, conteúdo, assinaturas, elaborador, QR Code de validação no pé da última página e rodapé
 * com endereço, telefone e paginação.
 */
public final class GeradorPdfDocumento {

    private static final float LARGURA_UTIL = 459;
    private static final Color TEXTO = Color.decode("#172033");
    private static final Color TITULO = Color.decode("#111827");
    private static final Color SECUNDARIO = Color.decode("#334155");
    private static final Color APOIO = Color.decode("#475569");
    private static final Color DISCRETO = Color.decode("#64748b");
    private static final Color LINHA = Color.decode("#94a3b8");
    private static final Color CANCELADO = Color.decode("#b91c1c");
    private static final float ESPACO_ANTES_VALIDACAO = 10;
    private static final float TAMANHO_BRASAO = 42;

    private record Fontes(BaseFont regular, BaseFont negrito, BaseFont italico, BaseFont negritoItalico) {

        Font fonte(BaseFont base, float tamanho, Color cor) {
            return new Font(base, tamanho, Font.NORMAL, cor);
        }

        BaseFont para(Trecho trecho) {
            if (trecho.negrito() && trecho.italico()) {
                return negritoItalico;
            }
            return trecho.negrito() ? negrito : trecho.italico() ? italico : regular;
        }
    }

    private GeradorPdfDocumento() {
    }

    public static byte[] gerar(DetalheDocumento detalhe, InstituicaoDocumento instituicao, RodapeDocumento rodape, byte[] brasao,
            String urlBaseValidacao) {
        try {
            Fontes fontes = carregarFontes();
            ByteArrayOutputStream conteudo = new ByteArrayOutputStream();
            Document documento = new Document(PageSize.A4, 68, 68, 136, 72);
            PdfWriter escritor = PdfWriter.getInstance(documento, conteudo);
            escritor.setPageEvent(new Cabecalho(detalhe, instituicao, brasao, fontes));
            documento.addTitle(detalhe.assunto());
            documento.addAuthor(detalhe.nomeElaborador());
            documento.addSubject(detalhe.nomeTipo() + " " + (detalhe.numero() != null ? detalhe.numero() : "Rascunho"));
            documento.open();

            if (detalhe.cancelamento() != null) {
                documento.add(faixaCancelamento(detalhe, fontes));
            }
            String identificacao = detalhe.nomeTipo().toUpperCase(Locale.ROOT) + " - Nº " + (detalhe.numero() != null ? detalhe.numero() : "RASCUNHO")
                    + (detalhe.siglaOrigem() != null ? "  " + detalhe.siglaOrigem() : "");
            documento.add(paragrafo(new Phrase(identificacao, fontes.fonte(fontes.negrito(), 10, TITULO)), Element.ALIGN_LEFT, 0, 0));
            String data = Tempo.dataPorExtenso(detalhe.enviadoEm() != null ? detalhe.enviadoEm() : detalhe.atualizadoEm());
            documento.add(paragrafo(new Phrase(instituicao.cidade().toUpperCase(Locale.ROOT) + " - " + instituicao.uf() + ", " + data + ".",
                    fontes.fonte(fontes.negrito(), 9.5f, TITULO)), Element.ALIGN_RIGHT, 6, 0));
            Phrase destinatarios = new Phrase();
            destinatarios.add(new Chunk("Destinatário(s): ", fontes.fonte(fontes.regular(), 10, TITULO)));
            destinatarios.add(new Chunk(rotuloDestinatarios(detalhe), fontes.fonte(fontes.negrito(), 10, TITULO)));
            documento.add(paragrafo(destinatarios, Element.ALIGN_LEFT, 12, 0));
            Phrase assunto = new Phrase();
            assunto.add(new Chunk("Assunto: ", fontes.fonte(fontes.regular(), 10, TITULO)));
            assunto.add(new Chunk(detalhe.assunto(), fontes.fonte(fontes.negrito(), 10, TITULO)));
            documento.add(paragrafo(assunto, Element.ALIGN_LEFT, 7, 13));

            for (Bloco bloco : ConversorConteudoPdf.blocos(detalhe.conteudo())) {
                adicionarBloco(documento, bloco, fontes);
            }

            List<AssinaturaRegistrada> validas = detalhe.assinaturas().stream().filter(AssinaturaRegistrada::valida).toList();
            if (!detalhe.assinaturas().isEmpty()) {
                boolean primeira = true;
                for (AssinaturaRegistrada assinatura : validas) {
                    Paragraph bloco = new Paragraph();
                    bloco.setAlignment(Element.ALIGN_CENTER);
                    bloco.add(new Chunk(assinatura.nomeAssinante() + "\n", fontes.fonte(fontes.negrito(), 10, TEXTO)));
                    bloco.add(new Chunk(assinatura.cargoAssinante() + "\n", fontes.fonte(fontes.regular(), 9.5f, TEXTO)));
                    bloco.add(new Chunk(assinatura.setorAssinante() + "\n", fontes.fonte(fontes.regular(), 8.5f, SECUNDARIO)));
                    bloco.add(new Chunk("Assinado eletronicamente em " + Tempo.dataHora(assinatura.assinadoEm()), fontes.fonte(fontes.regular(), 8, APOIO)));
                    documento.add(manterJunto(bloco, 0, primeira ? 16 : 8, 0));
                    primeira = false;
                }
            } else {
                documento.add(paragrafo(new Phrase("Documento ainda não assinado eletronicamente.", fontes.fonte(fontes.italico(), 9, DISCRETO)),
                        Element.ALIGN_CENTER, 16, 0));
            }

            String elaborador = "Elaborado por: " + detalhe.nomeElaborador() + (detalhe.cargoElaborador() != null ? " - " + detalhe.cargoElaborador() : "");
            documento.add(paragrafo(new Phrase(elaborador, fontes.fonte(fontes.regular(), 8.5f, SECUNDARIO)), Element.ALIGN_LEFT, 16, 0));

            if (!validas.isEmpty()) {
                fixarAcimaDoRodape(documento, escritor, quadroValidacao(validas.get(0).codigoValidacao(), urlBaseValidacao, fontes));
            }
            documento.close();
            return paginar(conteudo.toByteArray(), instituicao.razaoSocial(), rodape, fontes, detalhe.cancelamento() != null);
        } catch (DocumentException | IOException erro) {
            throw new IllegalStateException("Não foi possível gerar o PDF do documento.", erro);
        }
    }

    /** Destinatários por nome do setor; envio a todos sem destinatários registrados usa o texto genérico. */
    public static String rotuloDestinatarios(DetalheDocumento detalhe) {
        if (detalhe.enviarTodos() && detalhe.destinatarios().isEmpty()) {
            return "Todos os setores ativos, exceto o setor de origem";
        }
        return detalhe.destinatarios().stream()
                .map(d -> d.nomeUsuario() != null ? d.nomeUsuario() + " - " + d.nomeSetor() : d.nomeSetor())
                .collect(Collectors.joining("; "));
    }

    /** Aviso no topo da primeira página de um documento cancelado, com data, responsável e motivo. */
    private static PdfPTable faixaCancelamento(DetalheDocumento detalhe, Fontes fontes) {
        Paragraph texto = new Paragraph();
        texto.setLeading(12);
        texto.add(new Chunk("DOCUMENTO CANCELADO em " + Tempo.dataHora(detalhe.cancelamento().canceladoEm())
                + (detalhe.cancelamento().nomeResponsavel() != null ? " por " + detalhe.cancelamento().nomeResponsavel() : "") + "\n",
                fontes.fonte(fontes.negrito(), 9.5f, CANCELADO)));
        texto.add(new Chunk("Motivo: " + detalhe.cancelamento().motivo(), fontes.fonte(fontes.regular(), 9, CANCELADO)));
        PdfPCell celula = new PdfPCell();
        celula.addElement(texto);
        celula.setBorderColor(CANCELADO);
        celula.setBorderWidth(1);
        celula.setPadding(7);
        celula.setPaddingTop(3);
        PdfPTable quadro = new PdfPTable(1);
        quadro.setWidthPercentage(100);
        quadro.setSpacingAfter(12);
        quadro.addCell(celula);
        return quadro;
    }

    private static Paragraph paragrafo(Phrase frase, int alinhamento, float antes, float depois) {
        Paragraph paragrafo = new Paragraph(frase);
        paragrafo.setAlignment(alinhamento);
        paragrafo.setSpacingBefore(antes);
        paragrafo.setSpacingAfter(depois);
        return paragrafo;
    }

    private static void adicionarBloco(Document documento, Bloco bloco, Fontes fontes) throws DocumentException {
        int alinhamento = switch (bloco.alinhamento()) {
            case "center" -> Element.ALIGN_CENTER;
            case "right" -> Element.ALIGN_RIGHT;
            case "justify" -> Element.ALIGN_JUSTIFIED;
            default -> Element.ALIGN_LEFT;
        };
        if (bloco.imagem() != null) {
            try {
                Image imagem = Image.getInstance(bloco.imagem());
                imagem.scaleToFit(360, 220);
                imagem.setAlignment(alinhamento == Element.ALIGN_RIGHT ? Image.RIGHT : alinhamento == Element.ALIGN_CENTER ? Image.MIDDLE : Image.LEFT);
                imagem.setSpacingAfter(8);
                documento.add(imagem);
            } catch (IOException | RuntimeException erro) {
                documento.add(paragrafo(new Phrase("[Imagem não pôde ser renderizada]", fontes.fonte(fontes.italico(), 8, DISCRETO)), Element.ALIGN_LEFT, 0, 4));
            }
            return;
        }
        Paragraph paragrafo = new Paragraph();
        paragrafo.setLeading(bloco.tamanho() * 1.2f + 2);
        for (Trecho trecho : bloco.trechos()) {
            Font fonte = new Font(fontes.para(trecho), bloco.tamanho(), trecho.sublinhado() ? Font.UNDERLINE : Font.NORMAL, TEXTO);
            paragrafo.add(new Chunk(trecho.texto(), fonte));
        }
        paragrafo.setAlignment(alinhamento);
        documento.add(manterJunto(paragrafo, bloco.recuo(), bloco.antes(), bloco.depois() * bloco.tamanho() / 12f + 2));
    }

    /**
     * Envolve o parágrafo em uma tabela de célula única: blocos que cabem em uma página não são divididos entre
     * páginas, e o alinhamento do parágrafo é preservado (o keepTogether do próprio parágrafo o descarta).
     */
    private static PdfPTable manterJunto(Paragraph paragrafo, float recuo, float antes, float depois) {
        PdfPTable tabela = new PdfPTable(1);
        tabela.setTotalWidth(LARGURA_UTIL);
        tabela.setLockedWidth(true);
        tabela.setKeepTogether(true);
        tabela.setSpacingBefore(antes);
        tabela.setSpacingAfter(depois);
        PdfPCell celula = new PdfPCell();
        celula.setBorder(Rectangle.NO_BORDER);
        celula.setPadding(0);
        celula.setPaddingLeft(recuo);
        celula.setPaddingBottom(2);
        celula.addElement(paragrafo);
        tabela.addCell(celula);
        return tabela;
    }

    private static PdfPTable quadroValidacao(String codigo, String urlBaseValidacao, Fontes fontes) throws DocumentException, IOException {
        String url = urlBaseValidacao + "/#validar/" + codigo;
        PdfPTable quadro = new PdfPTable(new float[] { 86, LARGURA_UTIL - 86 });
        quadro.setTotalWidth(LARGURA_UTIL);
        quadro.setLockedWidth(true);
        Image qr = Image.getInstance(GeradorQrCode.png(url, 120));
        qr.scaleAbsolute(74, 74);
        PdfPCell celulaQr = new PdfPCell(qr, false);
        celulaQr.setBorder(Rectangle.NO_BORDER);
        quadro.addCell(celulaQr);
        PdfPCell texto = new PdfPCell();
        texto.setBorder(Rectangle.NO_BORDER);
        texto.addElement(new Paragraph("Código de autenticidade: " + codigo, fontes.fonte(fontes.negrito(), 8.5f, TEXTO)));
        Paragraph explicacao = new Paragraph("A autenticidade e a integridade deste documento podem ser verificadas pelo QR Code ou pelo validador público do sistema.",
                fontes.fonte(fontes.regular(), 8, APOIO));
        explicacao.setSpacingBefore(4);
        texto.addElement(explicacao);
        Paragraph endereco = new Paragraph(url, fontes.fonte(fontes.regular(), 7, DISCRETO));
        endereco.setSpacingBefore(4);
        texto.addElement(endereco);
        quadro.addCell(texto);
        return quadro;
    }

    /**
     * Desenha o quadro de autenticidade encostado na margem inferior da última página, logo acima do rodapé.
     * Se não couber abaixo do conteúdo da página atual, vai sozinho para uma nova página, também no pé.
     */
    private static void fixarAcimaDoRodape(Document documento, PdfWriter escritor, PdfPTable quadro) {
        float altura = quadro.getTotalHeight();
        float base = documento.bottomMargin();
        if (escritor.getVerticalPosition(true) - ESPACO_ANTES_VALIDACAO < base + altura) {
            documento.newPage();
            escritor.setPageEmpty(false);
        }
        quadro.writeSelectedRows(0, -1, documento.leftMargin(), base + altura, escritor.getDirectContent());
    }

    /**
     * Rodapé de todas as páginas: linha separadora, endereço (secretaria ou prefeitura), telefone e paginação.
     * Fica abaixo da margem inferior (72 pt), sem invadir o conteúdo.
     */
    private static byte[] paginar(byte[] pdf, String razaoSocial, RodapeDocumento rodape, Fontes fontes, boolean cancelado) throws IOException, DocumentException {
        PdfReader leitor = new PdfReader(pdf);
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        PdfStamper carimbo = new PdfStamper(leitor, saida);
        int total = leitor.getNumberOfPages();
        for (int pagina = 1; pagina <= total; pagina++) {
            PdfContentByte camada = carimbo.getOverContent(pagina);
            if (cancelado) {
                marcaCancelado(camada, leitor.getPageSize(pagina), fontes);
            }
            Paragraph texto = new Paragraph();
            texto.setAlignment(Element.ALIGN_CENTER);
            texto.setLeading(9);
            if (rodape != null && rodape.endereco() != null) {
                texto.add(new Chunk(rodape.endereco() + "\n", fontes.fonte(fontes.regular(), 7.5f, SECUNDARIO)));
            }
            if (rodape != null && rodape.telefone() != null) {
                texto.add(new Chunk("Telefone: " + rodape.telefone() + "\n", fontes.fonte(fontes.regular(), 7.5f, SECUNDARIO)));
            }
            texto.add(new Chunk(razaoSocial + " • Página " + pagina + " de " + total, fontes.fonte(fontes.regular(), 7, DISCRETO)));
            camada.saveState();
            camada.setColorStroke(LINHA);
            camada.setLineWidth(0.5f);
            camada.moveTo(68, 58);
            camada.lineTo(68 + LARGURA_UTIL, 58);
            camada.stroke();
            camada.restoreState();
            ColumnText coluna = new ColumnText(camada);
            coluna.setSimpleColumn(68, 14, 68 + LARGURA_UTIL, 55);
            coluna.addElement(texto);
            coluna.go();
        }
        carimbo.close();
        leitor.close();
        return saida.toByteArray();
    }

    /** Marca d'água diagonal e translúcida "CANCELADO" no centro da página. */
    private static void marcaCancelado(PdfContentByte camada, Rectangle pagina, Fontes fontes) {
        PdfGState transparencia = new PdfGState();
        transparencia.setFillOpacity(0.16f);
        camada.saveState();
        camada.setGState(transparencia);
        camada.beginText();
        camada.setColorFill(CANCELADO);
        camada.setFontAndSize(fontes.negrito(), 92);
        camada.showTextAligned(Element.ALIGN_CENTER, "CANCELADO", pagina.getWidth() / 2, pagina.getHeight() / 2, 45);
        camada.endText();
        camada.restoreState();
    }

    private static Fontes carregarFontes() throws IOException, DocumentException {
        String diretorio = System.getenv().getOrDefault("DOCUMENT_FONT_DIR", "/usr/share/fonts/dejavu");
        if (Files.exists(Path.of(diretorio, "DejaVuSans.ttf"))) {
            return new Fontes(fonteEmbutida(diretorio, "DejaVuSans.ttf"), fonteEmbutida(diretorio, "DejaVuSans-Bold.ttf"),
                    fonteEmbutida(diretorio, "DejaVuSans-Oblique.ttf"), fonteEmbutida(diretorio, "DejaVuSans-BoldOblique.ttf"));
        }
        return new Fontes(BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED),
                BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED),
                BaseFont.createFont(BaseFont.HELVETICA_OBLIQUE, BaseFont.CP1252, BaseFont.NOT_EMBEDDED),
                BaseFont.createFont(BaseFont.HELVETICA_BOLDOBLIQUE, BaseFont.CP1252, BaseFont.NOT_EMBEDDED));
    }

    private static BaseFont fonteEmbutida(String diretorio, String arquivo) throws IOException, DocumentException {
        return BaseFont.createFont(Path.of(diretorio, arquivo).toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    }

    /** Cabeçalho institucional desenhado ao final de cada página. */
    private static final class Cabecalho extends PdfPageEventHelper {
        private final DetalheDocumento detalhe;
        private final InstituicaoDocumento instituicao;
        private final byte[] brasao;
        private final Fontes fontes;

        private Cabecalho(DetalheDocumento detalhe, InstituicaoDocumento instituicao, byte[] brasao, Fontes fontes) {
            this.detalhe = detalhe;
            this.instituicao = instituicao;
            this.brasao = brasao;
            this.fontes = fontes;
        }

        @Override
        public void onEndPage(PdfWriter escritor, Document documento) {
            PdfContentByte camada = escritor.getDirectContent();
            float topo = documento.getPageSize().getHeight();
            float centro = documento.getPageSize().getWidth() / 2;
            // Brasão centralizado no topo; abaixo, as linhas centralizadas com a mesma fonte e cor do rodapé.
            if (brasao != null) {
                try {
                    Image imagem = Image.getInstance(brasao);
                    imagem.scaleToFit(TAMANHO_BRASAO, TAMANHO_BRASAO);
                    imagem.setAbsolutePosition(centro - imagem.getScaledWidth() / 2,
                            topo - 22 - TAMANHO_BRASAO + (TAMANHO_BRASAO - imagem.getScaledHeight()) / 2);
                    camada.addImage(imagem);
                } catch (IOException | RuntimeException erro) {
                    // Brasão inválido não impede a emissão.
                }
            }
            float base = topo - 79;
            if (instituicao.nomeEstado() != null && !instituicao.nomeEstado().isBlank()) {
                linha(camada, instituicao.nomeEstado().toUpperCase(Locale.ROOT), 8.5f, base);
                base -= 11;
            }
            linha(camada, instituicao.razaoSocial().toUpperCase(Locale.ROOT), 9, base);
            linha(camada, detalhe.nomeSecretariaOrigem().toUpperCase(Locale.ROOT), 8.5f, base - 11);
            linha(camada, detalhe.nomeSetorOrigem().toUpperCase(Locale.ROOT), 8.5f, base - 22);
            camada.saveState();
            camada.setColorStroke(LINHA);
            camada.setLineWidth(0.5f);
            camada.moveTo(68, topo - 120);
            camada.lineTo(68 + LARGURA_UTIL, topo - 120);
            camada.stroke();
            camada.restoreState();
        }

        private void linha(PdfContentByte camada, String texto, float tamanho, float base) {
            ColumnText coluna = new ColumnText(camada);
            coluna.setSimpleColumn(new Phrase(texto, fontes.fonte(fontes.regular(), tamanho, SECUNDARIO)), 68, base - 4, 68 + LARGURA_UTIL,
                    base + tamanho + 2, tamanho + 1, Element.ALIGN_CENTER);
            try {
                coluna.go();
            } catch (DocumentException erro) {
                throw new IllegalStateException(erro);
            }
        }
    }
}
