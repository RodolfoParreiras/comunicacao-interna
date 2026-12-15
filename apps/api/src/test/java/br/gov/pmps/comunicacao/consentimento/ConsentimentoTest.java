package br.gov.pmps.comunicacao.consentimento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.Aceito;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.TermoConsentimento;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.VersaoTermo;
import br.gov.pmps.comunicacao.documento.RepositorioDocumentos;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class ConsentimentoTest {

    private static final String USUARIO = "d1a0c7b2-6a41-4c4e-9d0f-1f2b3c4d5e6f";
    private static final String SETOR = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private static final String TERMO = "8b5d2f0e-3c1a-4e7b-9a6d-2f4e6a8c0b1d";
    private static final Instant PUBLICADO = Instant.parse("2026-12-15T12:00:00Z");
    private static final TermoConsentimento VIGENTE = new TermoConsentimento(TERMO, 2, "Termo de uso", "Conteúdo do termo de uso do sistema.",
            "a".repeat(64), PUBLICADO, "Gestora");
    private static final VersaoTermo VERSAO = new VersaoTermo(TERMO, 2, "Termo de uso", "Conteúdo do termo de uso do sistema.", "a".repeat(64),
            PUBLICADO, "Gestora", true);

    private final AtomicReference<Ator> aceitoPor = new AtomicReference<>();
    private final AtomicReference<String> agente = new AtomicReference<>();
    private final AtomicReference<String> publicado = new AtomicReference<>();
    private boolean aceitou;

    private RepositorioConsentimento repositorio() {
        return Falso.de(RepositorioConsentimento.class)
                .quando("termoPendente", a -> aceitou ? null : VIGENTE)
                .quando("aceitar", a -> {
                    aceitou = true;
                    aceitoPor.set((Ator) a[1]);
                    agente.set((String) a[2]);
                    return new Aceito(2, Instant.parse("2026-12-15T13:00:00Z"));
                })
                .quando("listar", a -> List.of(VERSAO))
                .quando("obter", a -> VERSAO)
                .quando("publicar", a -> {
                    publicado.set(a[0] + "|" + a[1] + "|" + a[2]);
                    return new VersaoTermo("0c8f2a4e-1b3d-4f5a-8e7c-9d0b1a2c3e4f", 3, (String) a[0], (String) a[1], (String) a[2], PUBLICADO, "Gestora",
                            true);
                })
                .criar();
    }

    private MockMvc aplicacao(String... permissoes) {
        return AplicacaoTeste.padrao()
                .autenticacao(AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(USUARIO, SETOR, TipoUsuario.ADMINISTRADOR, true)).criar())
                .autorizacao(AplicacaoTeste.permissoes(permissoes))
                .documentos(Falso.de(RepositorioDocumentos.class).criar())
                .consentimento(repositorio())
                .montar();
    }

    private static MockHttpServletResponse executar(MockMvc app, MockHttpServletRequestBuilder requisicao) throws Exception {
        return app.perform(requisicao.cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO))).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder mutacao(MockHttpServletRequestBuilder requisicao) {
        return requisicao.header("Origin", AplicacaoTeste.ORIGEM).header("User-Agent", "Mozilla/5.0 Teste");
    }

    @Test
    void bloqueiaOSistemaAteOAceiteEInformaOTermoNaSessao() throws Exception {
        MockMvc app = aplicacao("document.read");
        MockHttpServletResponse bloqueada = executar(app, get("/api/v1/documents-dashboard"));
        assertThat(bloqueada.getStatus()).isEqualTo(403);
        assertThat(AplicacaoTeste.json(bloqueada).get("code").asText()).isEqualTo("CONSENT_REQUIRED");

        JsonNode sessao = AplicacaoTeste.json(executar(app, get("/api/v1/auth/session")));
        assertThat(sessao.get("pendingConsentTerm").get("id").asText()).isEqualTo(TERMO);
        assertThat(sessao.get("pendingConsentTerm").get("version").asInt()).isEqualTo(2);

        MockHttpServletResponse aceite = executar(app, mutacao(post("/api/v1/consent-terms/" + TERMO + "/acceptance")));
        assertThat(aceite.getStatus()).isEqualTo(201);
        assertThat(aceitoPor.get()).isEqualTo(new Ator(USUARIO, SETOR));
        assertThat(agente.get()).isEqualTo("Mozilla/5.0 Teste");
        assertThat(AplicacaoTeste.json(executar(app, get("/api/v1/auth/session"))).get("pendingConsentTerm").isNull()).isTrue();
    }

    @Test
    void aceiteExigeOrigemESessao() throws Exception {
        MockMvc app = aplicacao();
        assertThat(executar(app, post("/api/v1/consent-terms/" + TERMO + "/acceptance")).getStatus()).isEqualTo(403);
        assertThat(app.perform(mutacao(post("/api/v1/consent-terms/" + TERMO + "/acceptance"))).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(aceitoPor.get()).isNull();
    }

    @Test
    void publicarEListarVersoesExigemAPermissaoDoTermo() throws Exception {
        aceitou = true;
        MockMvc semPermissao = aplicacao("document.read");
        assertThat(executar(semPermissao, get("/api/v1/consent-terms")).getStatus()).isEqualTo(403);
        assertThat(executar(semPermissao, mutacao(post("/api/v1/consent-terms")).contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("title", "Termo", "content", "Conteúdo suficientemente longo.")))).getStatus()).isEqualTo(403);
        assertThat(publicado.get()).isNull();
    }

    @Test
    void publicaNovaVersaoComHashDoTextoEValidaOsCampos() throws Exception {
        aceitou = true;
        MockMvc app = aplicacao(ControladorConsentimento.PERMISSAO);
        MockHttpServletResponse criada = executar(app, mutacao(post("/api/v1/consent-terms")).contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("title", "  Termo de uso v3 ", "content", "Ao usar o sistema, o servidor concorda..."))));
        assertThat(criada.getStatus()).isEqualTo(201);
        assertThat(criada.getHeader("Location")).isEqualTo("/api/v1/consent-terms/0c8f2a4e-1b3d-4f5a-8e7c-9d0b1a2c3e4f");
        assertThat(publicado.get()).isEqualTo("Termo de uso v3|Ao usar o sistema, o servidor concorda...|"
                + ServicoConsentimento.hash("Termo de uso v3", "Ao usar o sistema, o servidor concorda..."));
        assertThat(ServicoConsentimento.hash("Termo de uso v3", "Ao usar o sistema, o servidor concorda...")).hasSize(64)
                .isNotEqualTo(ServicoConsentimento.hash("Termo de uso v3", "Ao usar o sistema, o servidor concorda!"));

        assertThat(executar(app, mutacao(post("/api/v1/consent-terms")).contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("title", "Termo", "content", "curto")))).getStatus()).isEqualTo(400);
        assertThat(executar(app, mutacao(post("/api/v1/consent-terms")).contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("title", "Termo", "content", "Conteúdo suficientemente longo.", "version", 9)))).getStatus())
                .isEqualTo(400);
    }

    @Test
    void naoExpoeRelatorioDeAceitesForaDaAuditoria() throws Exception {
        aceitou = true;
        MockMvc app = aplicacao(ControladorConsentimento.PERMISSAO);
        JsonNode lista = AplicacaoTeste.json(executar(app, get("/api/v1/consent-terms")));
        assertThat(lista.get("items").get(0).get("version").asInt()).isEqualTo(2);
        assertThat(lista.get("items").get(0).has("acceptedCount")).isFalse();
        assertThat(executar(app, get("/api/v1/consent-terms/" + TERMO + "/acceptances")).getStatus()).isEqualTo(404);
        assertThat(executar(app, get("/api/v1/consent-terms/" + TERMO + "/acceptances.csv")).getStatus()).isEqualTo(404);
    }
}
