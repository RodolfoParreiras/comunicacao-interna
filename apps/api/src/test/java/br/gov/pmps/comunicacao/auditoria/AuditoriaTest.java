package br.gov.pmps.comunicacao.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.EventoAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.FiltrosAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.PaginaAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.ResumoSeguranca;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class AuditoriaTest {

    private static final String SETOR = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private final AtomicReference<FiltrosAuditoria> filtrosRecebidos = new AtomicReference<>();
    private final AtomicReference<String> setorRecebido = new AtomicReference<>();

    private MockMvc aplicacao(boolean permitido) {
        RepositorioAuditoria repositorio = Falso.de(RepositorioAuditoria.class)
                .quando("listar", a -> {
                    FiltrosAuditoria filtros = (FiltrosAuditoria) a[0];
                    filtrosRecebidos.set(filtros);
                    setorRecebido.set((String) a[1]);
                    return new PaginaAuditoria(List.of(new EventoAuditoria(UUID.randomUUID().toString(), filtros.fonte(), "INFO", "Administrador", "admin",
                            "DOCUMENT_SENT", "document", UUID.randomUUID().toString(), Instant.parse("2026-08-31T12:00:00Z"))), 1, filtros.pagina(),
                            filtros.tamanhoPagina());
                })
                .quando("resumoSeguranca", a -> new ResumoSeguranca(2, 1, 1, 2))
                .criar();
        return AplicacaoTeste.padrao()
                .autenticacao(AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(UUID.randomUUID().toString(), SETOR, TipoUsuario.ADMINISTRADOR, true)).criar())
                .autorizacao(permitido ? AplicacaoTeste.permissoes("audit.read") : AplicacaoTeste.permissoes())
                .auditoria(repositorio)
                .montar();
    }

    private static MockHttpServletResponse consultar(MockMvc app, String url) throws Exception {
        return app.perform(get(url).cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO))).andReturn().getResponse();
    }

    @Test
    void negaConsultaSemAPermissaoDeAuditoria() throws Exception {
        assertThat(consultar(aplicacao(false), "/api/v1/audit-events").getStatus()).isEqualTo(403);
    }

    @Test
    void consultaSomenteOSetorAtivoComFiltrosEPaginacaoValidados() throws Exception {
        MockHttpServletResponse resposta = consultar(aplicacao(true),
                "/api/v1/audit-events?query=admin&action=DOCUMENT_SENT&resourceType=document&dateFrom=2026-08-01&dateTo=2026-08-31&page=2&pageSize=20");
        assertThat(resposta.getStatus()).isEqualTo(200);
        FiltrosAuditoria filtros = filtrosRecebidos.get();
        assertThat(setorRecebido.get()).isEqualTo(SETOR);
        assertThat(filtros.fonte()).isEqualTo("administrative");
        assertThat(filtros.busca()).isEqualTo("admin");
        assertThat(filtros.acao()).isEqualTo("DOCUMENT_SENT");
        assertThat(filtros.tipoRecurso()).isEqualTo("document");
        assertThat(filtros.pagina()).isEqualTo(2);
        assertThat(filtros.tamanhoPagina()).isEqualTo(20);
        assertThat(filtros.dataInicial()).isEqualTo(Instant.parse("2026-08-01T03:00:00.000Z"));
        assertThat(filtros.dataFinal()).isEqualTo(Instant.parse("2026-09-01T02:59:59.999Z"));
    }

    @Test
    void resumeEventosCriticosEExportaSomenteEventosAutorizados() throws Exception {
        MockMvc app = aplicacao(true);
        MockHttpServletResponse resumo = consultar(app, "/api/v1/audit-events/security-summary");
        assertThat(resumo.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resumo).get("loginFailures24h").asInt()).isEqualTo(2);
        assertThat(AplicacaoTeste.json(resumo).get("criticalEvents24h").asInt()).isEqualTo(2);
        assertThat(AplicacaoTeste.json(resumo).get("retentionMode").asText()).isEqualTo("NO_AUTOMATIC_DELETION");

        MockHttpServletResponse csv = consultar(app, "/api/v1/audit-events.csv?source=authentication");
        assertThat(csv.getStatus()).isEqualTo(200);
        assertThat(csv.getContentType()).contains("text/csv");
        assertThat(csv.getContentAsString(StandardCharsets.UTF_8)).contains("\"Autenticação\"").startsWith("﻿");
    }

    @Test
    void rejeitaPeriodoInvertido() throws Exception {
        assertThat(consultar(aplicacao(true), "/api/v1/audit-events?dateFrom=2026-09-01&dateTo=2026-08-01").getStatus()).isEqualTo(400);
    }
}
