package br.gov.pmps.comunicacao.compatibilidade;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.gov.pmps.comunicacao.autenticacao.AutenticacaoDoisFatores;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenhaArgon2;
import br.gov.pmps.comunicacao.comum.JsonCanonico;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.documento.IntegridadeAssinatura;
import br.gov.pmps.comunicacao.documento.IntegridadeAssinatura.ConteudoAssinado;

/**
 * Garante que dados gravados pela versão anterior da API continuam válidos: as amostras foram geradas com a
 * implementação em Node.js (argon2id, AES-256-GCM, JSON.stringify, SHA-256 e HMAC-SHA256).
 */
class CompatibilidadeDadosTest {

    private static final String CONTEUDO = "<p style=\"text-align:justify\">Conteúdo com acentuação, <strong>negrito</strong>, barra \\ e controle \u0001\n\ttab & <tag></p>";
    private static final ConteudoAssinado DOCUMENTO = new ConteudoAssinado(
            "0b8f1c52-3a1e-4f7a-9d55-2f0e6c1a7b10", "5e2d8a41-7c3b-4b9e-8f21-6a4d3c2b1e09", "1288e864-787a-43a6-8fb1-af44bab0fbf8",
            "Solicitação de \"providências\" — teste", CONTEUDO, Instant.parse("2026-08-31T15:04:05.123Z"), false,
            List.of("8c38d737-d613-4f43-8cdb-6098b499fefc:", "3f1c1b5e-0d0a-4f43-9a4e-5f7e2b8c9d10:"),
            List.of("a1b2c3d4-0000-4000-8000-000000000001:" + "f".repeat(64)), "INTERNAL", "f6d08662-808a-40e9-8990-ff38fc28a85e");

    @Test
    void verificaSenhaGravadaPelaVersaoAnterior() {
        String hashNode = "$argon2id$v=19$m=19456,t=2,p=1$Z9cvKkIZhfVwG/FuMW189A$w9ovJcknhVJ6Hz/H1THJIQf0eh0kbsoIFcMYZ4WSaKc";
        CodificadorSenhaArgon2 codificador = new CodificadorSenhaArgon2();
        assertThat(codificador.verificar(hashNode, "senha-de-teste-segura")).isTrue();
        assertThat(codificador.verificar(hashNode, "senha-incorreta")).isFalse();
        assertThat(codificador.gerarHash("qualquer")).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
    }

    @Test
    void decifraSegredoMfaGravadoPelaVersaoAnterior() {
        String cifradoNode = "sXvrSkSgnSDtXk1r.xRJRXwO25b3sj3tWDJe80w.WHxVD3c-MB73h-qyQPA3YA";
        assertThat(AutenticacaoDoisFatores.decifrarSegredo(cifradoNode, "uma-chave-de-teste-com-mais-de-32-caracteres")).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void serializaComoJsonStringify() {
        String esperado = "{\"subject\":\"Solicitação de \\\"providências\\\" — teste\",\"content\":\"barra \\\\ e controle \\u0001\\n\\ttab & <tag>\",\"deadline\":null,\"ok\":false,\"lista\":[\"a\"]}";
        assertThat(JsonCanonico.serializar(Mapas.de("subject", "Solicitação de \"providências\" — teste", "content", "barra \\ e controle \u0001\n\ttab & <tag>",
                "deadline", null, "ok", false, "lista", List.of("a")))).isEqualTo(esperado);
    }

    @Test
    void reproduzHashEProvaDasAssinaturasExistentes() {
        String hash = IntegridadeAssinatura.hashConteudo(DOCUMENTO);
        assertThat(hash).isEqualTo("227495529ba3acf211aed2e1400627ff76abf72b9d1049491c365e9e32a45de9");
        assertThat(IntegridadeAssinatura.prova("development-only-change-this-signing-secret", hash, "48986967-c611-4b49-bf39-a20bed047319",
                Instant.parse("2026-08-28T12:30:00.456Z"), "ABCDEF1234567890"))
                .isEqualTo("4c5117b2dd9443b0e95892c05b258c59001e4d9ebca8e37e5ad3e0ed76b6024d");
    }

    @Test
    void reproduzHashLegadoDeDocumentosNumeradosAntigos() {
        assertThat(IntegridadeAssinatura.hashLegado(DOCUMENTO.documentoId(), DOCUMENTO.versaoId(), DOCUMENTO.assunto(), CONTEUDO, "1/2026",
                "INTERNAL", DOCUMENTO.setorOrigemId())).isEqualTo("da3a82de8baf36df51979595770a19767b3d520c5f674125e860d3a6d1998fc2");
    }
}
