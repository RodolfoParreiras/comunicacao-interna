package br.gov.pmps.comunicacao.tipodocumental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class TiposDocumentaisTest {

    private final AtomicReference<TipoDocumental> criado = new AtomicReference<>();

    private MockMvc aplicacao(boolean permitido) {
        RepositorioTiposDocumentais repositorio = Falso.neutro(RepositorioTiposDocumentais.class)
                .quando("listar", a -> List.of())
                .quando("criar", a -> { criado.set((TipoDocumental) a[0]); return Map.of("id", UUID.randomUUID().toString()); })
                .criar();
        return AplicacaoTeste.padrao()
                .autenticacao(AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao("48986967-c611-4b49-bf39-a20bed047319",
                        "f6d08662-808a-40e9-8990-ff38fc28a85e", TipoUsuario.ADMINISTRADOR, true)).criar())
                .autorizacao(permitido ? AplicacaoTeste.permissoes("document_types.manage") : AplicacaoTeste.permissoes())
                .tiposDocumentais(repositorio)
                .montar();
    }

    private static int criar(MockMvc app, Map<String, Object> dados) throws Exception {
        return app.perform(post("/api/v1/document-types").header("Origin", AplicacaoTeste.ORIGEM)
                .cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)).contentType(MediaType.APPLICATION_JSON).content(Json.escrever(dados)))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void negaConsultaSemPermissaoDeConfiguracao() throws Exception {
        int status = aplicacao(false).perform(get("/api/v1/document-types").cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)))
                .andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(403);
    }

    @Test
    void cadastraPoliticaFlexivelDeNumeracao() throws Exception {
        assertThat(criar(aplicacao(true), Map.of("name", "Comunicação Interna", "code", "ci", "numberingScope", "UNIT", "annualReset", true,
                "active", true, "templateBody", "Senhor(a),\n\n"))).isEqualTo(201);
        assertThat(criado.get().codigo()).isEqualTo("CI");
        assertThat(criado.get().escopoNumeracao()).isEqualTo("UNIT");
        assertThat(criado.get().reinicioAnual()).isTrue();
    }

    @Test
    void rejeitaCodigoForaDoPadraoInstitucional() throws Exception {
        assertThat(criar(aplicacao(true), Map.of("name", "Ofício", "code", "<script>", "numberingScope", "GLOBAL", "annualReset", true, "active", true)))
                .isEqualTo(400);
    }
}
