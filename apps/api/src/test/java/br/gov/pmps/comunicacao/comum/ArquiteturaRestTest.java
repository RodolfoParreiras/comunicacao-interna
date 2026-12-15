package br.gov.pmps.comunicacao.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.FiltrosListagem;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificador;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PaginaDocumentos;
import br.gov.pmps.comunicacao.documento.RepositorioDocumentos;
import br.gov.pmps.comunicacao.organizacao.RepositorioOrganizacao;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

/** Contrato REST comum: validação estrita, códigos HTTP, cabeçalhos de cache e isolamento das camadas. */
class ArquiteturaRestTest {

    private static final String USUARIO = "48986967-c611-4b49-bf39-a20bed047319";
    private static final String SETOR = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private static final String TIPO = "1288e864-787a-43a6-8fb1-af44bab0fbf8";
    private static final String DESTINO = "8c38d737-d613-4f43-8cdb-6098b499fefc";
    private static final String CRIADO = "0b7f4c1e-2a3d-4e5f-8a9b-1c2d3e4f5a6b";

    private MockMvc aplicacao(RepositorioOrganizacao organizacao, String... permissoes) {
        RepositorioDocumentos documentos = Falso.de(RepositorioDocumentos.class)
                .quando("criarRascunho", a -> new Identificador(CRIADO))
                .quando("listar", a -> {
                    FiltrosListagem filtros = (FiltrosListagem) a[0];
                    return new PaginaDocumentos(List.of(), 0, filtros.pagina(), filtros.tamanhoPagina());
                })
                .criar();
        var autenticacao = AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(USUARIO, SETOR, TipoUsuario.ADMINISTRADOR, true)).criar();
        var app = AplicacaoTeste.padrao().autenticacao(autenticacao).autorizacao(AplicacaoTeste.permissoes(permissoes)).documentos(documentos);
        if (organizacao != null) {
            app.organizacao(organizacao);
        }
        return app.montar();
    }

    private static MockHttpServletRequestBuilder mutacao(MockHttpServletRequestBuilder requisicao) {
        return requisicao.cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)).header("Origin", AplicacaoTeste.ORIGEM);
    }

    private static MockHttpServletResponse executar(MockMvc app, MockHttpServletRequestBuilder requisicao) throws Exception {
        return app.perform(requisicao).andReturn().getResponse();
    }

    private static Map<String, Object> rascunho() {
        return Map.of("documentTypeId", TIPO, "subject", "Solicitação", "content", "<p>Texto</p>", "sendToAllUnits", false,
                "recipients", List.of(Map.of("unitId", DESTINO)));
    }

    @Test
    void respostasDaApiNaoSaoArmazenadasEmCache() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao(null, "document.read"),
                get("/api/v1/documents?box=inbox").cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(resposta.getHeaders("Cache-Control")).containsExactly("no-store");
    }

    @Test
    void recusaParametrosDeConsultaDesconhecidos() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao(null, "document.read"),
                get("/api/v1/documents?box=inbox&ordenarPor=senha").cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)));
        assertThat(resposta.getStatus()).isEqualTo(400);
    }

    @Test
    void criacaoResponde201ComLocalizacaoDoRecurso() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao(null, "document.create"),
                mutacao(post("/api/v1/documents")).contentType(MediaType.APPLICATION_JSON).content(Json.escrever(rascunho())));
        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(resposta.getHeader("Location")).isEqualTo("/api/v1/documents/" + CRIADO);
    }

    @Test
    void recusaCamposNaoPrevistosNoCorpo() throws Exception {
        Map<String, Object> corpo = new java.util.HashMap<>(rascunho());
        corpo.put("status", "SENT");
        MockHttpServletResponse resposta = executar(aplicacao(null, "document.create"),
                mutacao(post("/api/v1/documents")).contentType(MediaType.APPLICATION_JSON).content(Json.escrever(corpo)));
        assertThat(resposta.getStatus()).isEqualTo(400);
    }

    @Test
    void recusaCorpoQueNaoSejaJson() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao(null, "document.create"),
                mutacao(post("/api/v1/documents")).contentType(MediaType.TEXT_PLAIN).content("assunto=teste"));
        assertThat(resposta.getStatus()).isEqualTo(415);
    }

    @Test
    void registroInexistenteResponde404() throws Exception {
        RepositorioOrganizacao organizacao = Falso.de(RepositorioOrganizacao.class)
                .quando("atualizarSecretaria", a -> { throw FalhaNegocio.naoEncontrado("Secretaria não encontrada."); })
                .criar();
        MockHttpServletResponse resposta = executar(aplicacao(organizacao, "secretariats.manage"),
                mutacao(put("/api/v1/organization/secretariats/" + UUID.randomUUID())).contentType(MediaType.APPLICATION_JSON)
                        .content(Json.escrever(Map.of("name", "Administração", "active", true))));
        assertThat(resposta.getStatus()).isEqualTo(404);
        assertThat(AplicacaoTeste.json(resposta).path("error").asText()).isEqualTo("Secretaria não encontrada.");
    }

    @Test
    void registroDuplicadoResponde409SemExporDetalhesDoBanco() throws Exception {
        RepositorioOrganizacao organizacao = Falso.de(RepositorioOrganizacao.class)
                .quando("criarSecretaria", a -> { throw new DuplicateKeyException("duplicate key value violates unique constraint secretariats_name"); })
                .criar();
        MockHttpServletResponse resposta = executar(aplicacao(organizacao, "secretariats.manage"),
                mutacao(post("/api/v1/organization/secretariats")).contentType(MediaType.APPLICATION_JSON)
                        .content(Json.escrever(Map.of("name", "Administração"))));
        assertThat(resposta.getStatus()).isEqualTo(409);
        assertThat(resposta.getContentAsString()).doesNotContain("secretariats_name");
    }
}
