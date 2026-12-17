package br.gov.pmps.comunicacao.documento;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConteudoDocumentoTest {

    @Test
    void preservaFormatacaoInstitucionalPermitida() {
        assertThat(ConteudoDocumento.sanitizar("<h2 style=\"text-align:center\">Título</h2><p><strong>Texto</strong> <u>oficial</u></p>"))
                .contains("text-align:center");
    }

    @Test
    void preservaRecursosAvancadosSegurosDoEditor() {
        String resultado = ConteudoDocumento.sanitizar("<p style=\"line-height:1.5;color:#123456;background-color:#ffff00\">Texto<sup>2</sup><sub>n</sub></p>"
                + "<pre><code>const valor = 1;</code></pre><details><summary>Detalhes</summary><p>Conteúdo</p></details>"
                + "<div style=\"page-break-after:always\"><br></div>");
        assertThat(resultado).contains("line-height:1.5", "<sup>2</sup><sub>n</sub>", "<pre><code>const valor = 1;</code></pre>",
                "<details><summary>Detalhes</summary>", "page-break-after:always");
    }

    @Test
    void preservaRecuoEmNiveisEDescartaValoresForaDoPadrao() {
        assertThat(ConteudoDocumento.sanitizar("<p style=\"margin-left: 4em;\">Recuado</p>"))
                .isEqualTo("<p style=\"margin-left:4em\">Recuado</p>");
        assertThat(ConteudoDocumento.sanitizar("<p style=\"margin-left: -40px\">A</p><p style=\"margin-left: 3em\">B</p><p style=\"margin-left: 22em\">C</p>"))
                .isEqualTo("<p>A</p><p>B</p><p>C</p>");
    }

    @Test
    void removeScriptsEventosEProtocolosPerigosos() {
        String resultado = ConteudoDocumento.sanitizar("<p onclick=\"alert(1)\">Seguro</p><script>alert(2)</script><a href=\"javascript:alert(3)\">Link</a>");
        assertThat(resultado).isEqualTo("<p>Seguro</p><a target=\"_blank\" rel=\"noopener noreferrer\">Link</a>");
    }

    @Test
    void aceitaApenasImagensLocaisPngOuJpegIncorporadas() {
        String png = "data:image/png;base64,iVBORw0KGgo=";
        assertThat(ConteudoDocumento.sanitizar("<img src=\"" + png + "\" alt=\"Figura\">")).contains(png);
        assertThat(ConteudoDocumento.sanitizar("<img src=\"https://example.com/rastreio.png\"><img src=\"data:image/svg+xml;base64,PHN2Zz4=\">")).isEmpty();
    }

    @Test
    void preservaTachadoECorDeFundoGeradosPeloEditorDoNavegador() {
        assertThat(ConteudoDocumento.sanitizar("<p><strike>Revogado</strike> <span style=\"background-color: rgb(255, 255, 0);\">Destaque</span></p>"))
                .isEqualTo("<p><s>Revogado</s> <span style=\"background-color:rgb(255, 255, 0)\">Destaque</span></p>");
    }

    @Test
    void descartaCoresEEstilosForaDoPadraoPermitido() {
        assertThat(ConteudoDocumento.sanitizar("<p style=\"color: rgb(999999, 0, 0); background-color: url(x); text-align: center\">Texto</p>"))
                .isEqualTo("<p style=\"text-align:center\">Texto</p>");
    }

    @Test
    void preservaLinksSegurosForcandoNovaAba() {
        assertThat(ConteudoDocumento.sanitizar("<a href=\"https://www.pmps.gov.br\" target=\"_self\">Portal</a>"))
                .isEqualTo("<a href=\"https://www.pmps.gov.br\" target=\"_blank\" rel=\"noopener noreferrer\">Portal</a>");
    }

    @Test
    void exigeTextoVisivelOuImagem() {
        assertThat(ConteudoDocumento.possuiConteudo("<p>&nbsp;</p>")).isFalse();
        assertThat(ConteudoDocumento.possuiConteudo("<p>Texto</p>")).isTrue();
        assertThat(ConteudoDocumento.possuiConteudo("<img src=\"data:image/png;base64,iVBORw0KGgo=\" />")).isTrue();
    }
}
