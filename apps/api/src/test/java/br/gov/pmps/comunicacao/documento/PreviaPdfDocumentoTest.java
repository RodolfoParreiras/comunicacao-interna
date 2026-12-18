package br.gov.pmps.comunicacao.documento;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinaturaRegistrada;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Destinatario;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;

/**
 * Gera uma prévia de várias páginas para conferência visual do layout do PDF oficial.
 * Uso: mvn test -Dtest=PreviaPdfDocumentoTest -Dpdf.previa=/caminho/previa.pdf [-Dpdf.brasao=/caminho/brasao.png]
 */
class PreviaPdfDocumentoTest {

    @Test
    @EnabledIfSystemProperty(named = "pdf.previa", matches = ".+")
    void geraPreviaDoDocumentoOficial() throws Exception {
        String conteudo = "<h2 style=\"text-align:center\">Comunicado institucional</h2>"
                + IntStream.rangeClosed(1, 40).mapToObj(indice -> "<p style=\"text-align:justify\">Parágrafo institucional " + indice
                        + ": esta linha valida que cada bloco de conteúdo começa integralmente dentro da área útil da página, sem sobreposição com o cabeçalho.</p>")
                        .collect(Collectors.joining())
                + "<ul><li>Primeiro item <strong>prioritário</strong></li><li>Segundo item <em>complementar</em></li></ul>"
                + "<blockquote>Citação recuada do documento.</blockquote>";
        // Opcional: -Dpdf.brasao=/caminho/brasao.png para ver o cabeçalho com o brasão.
        String arquivoBrasao = System.getProperty("pdf.brasao");
        byte[] brasao = arquivoBrasao == null || arquivoBrasao.isBlank() ? null : Files.readAllBytes(Path.of(arquivoBrasao));
        AssinaturaRegistrada assinatura = new AssinaturaRegistrada("Adriani Pedroso", "Subsecretário de Ciência e Tecnologia",
                "Subsecretaria de Ciência e Tecnologia", "B3A0C50700ABCDEF", Instant.parse("2026-08-28T16:36:49Z"), true);
        byte[] pdf = GeradorPdfDocumento.gerar(GeradorPdfDocumentoTest.detalhe(conteudo, List.of(assinatura), false,
                List.of(new Destinatario(UUID.randomUUID().toString(), "Gabinete", "Gabinete do Prefeito", null, null))),
                InstituicaoDocumento.padrao(), GeradorPdfDocumentoTest.RODAPE, brasao, "http://localhost:8888");
        Path destino = Path.of(System.getProperty("pdf.previa"));
        Files.createDirectories(destino.toAbsolutePath().getParent());
        Files.write(destino, pdf);
    }
}
