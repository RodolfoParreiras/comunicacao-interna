package br.gov.pmps.comunicacao.documento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.TipoEventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AnexoArmazenado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Assinado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Cientificado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DadosRascunho;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Enviado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.FiltrosListagem;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificador;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificadores;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.MovimentoTipo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PaginaDocumentos;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Painel;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Periodo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RelatorioOperacional;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.TotaisRelatorio;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.ValidacaoAssinatura;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.VisaoUsuario;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class DocumentosTest {

    private static final String USUARIO = "48986967-c611-4b49-bf39-a20bed047319";
    private static final String SETOR = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private static final String TIPO = "1288e864-787a-43a6-8fb1-af44bab0fbf8";
    private static final String DESTINO = "8c38d737-d613-4f43-8cdb-6098b499fefc";
    private static final String OUTRO_DESTINO = "3f1c1b5e-0d0a-4f43-9a4e-5f7e2b8c9d10";

    private final AtomicReference<DadosRascunho> criado = new AtomicReference<>();
    private final AtomicReference<DadosRascunho> atualizado = new AtomicReference<>();
    private final AtomicReference<String> enviado = new AtomicReference<>();
    private final AtomicReference<FiltrosListagem> filtros = new AtomicReference<>();
    private final AtomicReference<String> ciente = new AtomicReference<>();
    private final AtomicReference<String> respondido = new AtomicReference<>();
    private final AtomicReference<List<String>> solicitados = new AtomicReference<>();
    private final AtomicReference<String> cancelada = new AtomicReference<>();
    private final AtomicReference<String> documentoCancelado = new AtomicReference<>();
    private final AtomicReference<EventoAutenticacao> eventoNegado = new AtomicReference<>();
    private String statusDetalhe;

    @BeforeEach
    void preparar() {
        statusDetalhe = "DRAFT";
    }

    private DetalheDocumento detalhe() {
        boolean enviadoDetalhe = "SENT".equals(statusDetalhe);
        return new DetalheDocumento(UUID.randomUUID().toString(), TIPO, enviadoDetalhe ? "1/2026" : null, "Teste", "", 1, statusDetalhe, "INTERNAL",
                null, false, SETOR, "Setor", "Secretaria", "SET", USUARIO, "Administrador", "Administrador", "Comunicação Interna",
                enviadoDetalhe ? Instant.parse("2026-08-28T12:00:00Z") : null, Instant.now(), List.of(), List.of(), List.of(), List.of(), false,
                List.of(), null, List.of(), new VisaoUsuario(true, false, true, false, false, false), null, null);
    }

    private RepositorioDocumentos repositorio() {
        return Falso.de(RepositorioDocumentos.class)
                .quando("criarRascunho", a -> { criado.set((DadosRascunho) a[0]); return new Identificador(UUID.randomUUID().toString()); })
                .quando("atualizarRascunho", a -> { atualizado.set((DadosRascunho) a[1]); return null; })
                .quando("enviar", a -> { enviado.set((String) a[0]); return new Enviado("1/2026"); })
                .quando("assinar", a -> new Assinado("ABCDEF1234567890", Instant.parse("2026-08-28T12:00:00Z")))
                .quando("solicitarAssinaturas", a -> {
                    @SuppressWarnings("unchecked")
                    List<String> setores = (List<String>) a[1];
                    solicitados.set(setores);
                    return new Identificadores(setores.stream().map(setor -> UUID.randomUUID().toString()).toList());
                })
                .quando("cancelar", a -> { documentoCancelado.set(a[0] + "|" + a[1]); return null; })
                .quando("cancelarSolicitacaoAssinatura", a -> { cancelada.set(a[0] + ":" + a[1]); return null; })
                .quando("registrarCiencia", a -> { ciente.set((String) a[0]); return new Cientificado(Instant.parse("2026-08-31T12:00:00Z")); })
                .quando("criarResposta", a -> { respondido.set((String) a[0]); return new Identificador(UUID.randomUUID().toString()); })
                .quando("obterPainel", a -> new Painel(2, 3, 1, 1, 4, 0, List.of(), List.of(), List.of(), List.of()))
                .quando("obterRelatorioSetor", a -> new RelatorioOperacional(new Periodo((Instant) a[0], (Instant) a[1]),
                        new TotaisRelatorio(12, 7, 8, 4, 1, 6.5), List.of(new MovimentoTipo(TIPO, "Comunicação Interna", 12, 7)), List.of()))
                .quando("obterAnexo", a -> new AnexoArmazenado("arquivo.pdf", "arquivo.pdf", "application/pdf", 100))
                .quando("validarAssinatura", a -> "ABCDEF1234567890".equals(a[0]) ? new ValidacaoAssinatura(true, (String) a[0], "1/2026",
                        "Comunicação Interna", "Secretaria / Setor", "Administrador", "Administrador", Instant.parse("2026-08-28T12:00:00Z"),
                        "a".repeat(64), null, List.of(
                                new ModelosDocumento.AssinanteValidado("Administrador", "Administrador", "Setor", Instant.parse("2026-08-28T12:00:00Z"), true, true),
                                new ModelosDocumento.AssinanteValidado("Servidora Convidada", "Diretora", "Gabinete", Instant.parse("2026-08-28T13:00:00Z"), true, false)))
                        : null)
                .quando("listar", a -> {
                    FiltrosListagem recebidos = (FiltrosListagem) a[0];
                    filtros.set(recebidos);
                    return new PaginaDocumentos(List.of(), 0, recebidos.pagina(), recebidos.tamanhoPagina());
                })
                .quando("obterPorId", a -> detalhe())
                .quando("obterInstituicaoDocumento", a -> InstituicaoDocumento.padrao())
                .quando("obterRodapeDocumento", a -> GeradorPdfDocumentoTest.RODAPE)
                .criar();
    }

    private MockMvc aplicacao(String... permissoes) {
        var autenticacao = AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(USUARIO, SETOR, TipoUsuario.ADMINISTRADOR, true))
                .quando("verificarSenhaUsuario", a -> "SenhaCorreta@123!".equals(a[1]))
                .quando("registrarEvento", a -> { eventoNegado.set((EventoAutenticacao) a[0]); return null; })
                .criar();
        return AplicacaoTeste.padrao().autenticacao(autenticacao).autorizacao(AplicacaoTeste.permissoes(permissoes)).documentos(repositorio()).montar();
    }

    private static MockHttpServletRequestBuilder sessao(MockHttpServletRequestBuilder requisicao) {
        return requisicao.cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO));
    }

    private static MockHttpServletRequestBuilder mutacao(MockHttpServletRequestBuilder requisicao, Object corpo) {
        sessao(requisicao).header("Origin", AplicacaoTeste.ORIGEM);
        if (corpo != null) {
            requisicao.contentType(MediaType.APPLICATION_JSON).content(Json.escrever(corpo));
        }
        return requisicao;
    }

    private static MockHttpServletResponse executar(MockMvc app, MockHttpServletRequestBuilder requisicao) throws Exception {
        return app.perform(requisicao).andReturn().getResponse();
    }

    private static Map<String, Object> rascunho(List<String> destinatarios, String conteudo) {
        return Map.of("documentTypeId", TIPO, "subject", "Solicitação de providências", "content", conteudo, "sendToAllUnits", false,
                "recipients", destinatarios.stream().map(setor -> Map.of("unitId", setor)).toList());
    }

    @Test
    void negaACaixaDocumentalSemPermissaoDeLeitura() throws Exception {
        assertThat(executar(aplicacao(), sessao(get("/api/v1/documents?box=inbox"))).getStatus()).isEqualTo(403);
    }

    @Test
    void aplicaFiltrosDeRecebidosIncluindoPeriodoEConteudoDoCorpo() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.read"), sessao(get("/api/v1/documents?box=inbox&query=memorando&bodyQuery=providencias"
                + "&documentTypeId=" + TIPO + "&originUnitId=" + DESTINO + "&attention=unread&dateFrom=2026-08-01&dateTo=2026-08-28&page=2&pageSize=10")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        FiltrosListagem recebidos = filtros.get();
        assertThat(recebidos.caixa()).isEqualTo("inbox");
        assertThat(recebidos.busca()).isEqualTo("memorando");
        assertThat(recebidos.buscaCorpo()).isEqualTo("providencias");
        assertThat(recebidos.tipoDocumentalId()).isEqualTo(TIPO);
        assertThat(recebidos.setorOrigemId()).isEqualTo(DESTINO);
        assertThat(recebidos.setorDestinoId()).isNull();
        assertThat(recebidos.atencao()).isEqualTo("unread");
        assertThat(recebidos.pagina()).isEqualTo(2);
        assertThat(recebidos.dataInicial()).isEqualTo(Instant.parse("2026-08-01T03:00:00.000Z"));
        assertThat(recebidos.dataFinal()).isEqualTo(Instant.parse("2026-08-29T02:59:59.999Z"));
    }

    @Test
    void retornaIndicadoresDocumentaisLimitadosAoSetorAtivo() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.read"), sessao(get("/api/v1/documents-dashboard")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).get("unread").asInt()).isEqualTo(2);
        assertThat(AplicacaoTeste.json(resposta).get("drafts").asInt()).isEqualTo(4);
    }

    @Test
    void retornaRelatorioOperacionalSomenteComPermissaoEPeriodoValido() throws Exception {
        MockMvc app = aplicacao("reports.unit");
        MockHttpServletResponse resposta = executar(app, sessao(get("/api/v1/reports/unit?dateFrom=2026-08-01&dateTo=2026-08-31")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).get("totals").get("received").asInt()).isEqualTo(12);
        assertThat(AplicacaoTeste.json(resposta).get("totals").get("averageAcknowledgementHours").asDouble()).isEqualTo(6.5);
        assertThat(executar(app, sessao(get("/api/v1/reports/unit?dateFrom=2026-09-01&dateTo=2026-08-01"))).getStatus()).isEqualTo(400);
    }

    @Test
    void exportaORelatorioAutorizadoEmCsvCompativelComPlanilhas() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("reports.unit"), sessao(get("/api/v1/reports/unit.csv?dateFrom=2026-08-01&dateTo=2026-08-31")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(resposta.getContentType()).contains("text/csv");
        assertThat(resposta.getHeader("Content-Disposition")).contains("RELATORIO-OPERACIONAL-2026-08-01-2026-08-31.csv");
        String csv = resposta.getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("﻿").contains("\"Documentos recebidos\";\"12\"").contains("\"Tempo médio de ciência (horas)\";\"6.5\"");
    }

    @Test
    void aplicaDestinatarioEmEnviadosERejeitaPeriodoInvertido() throws Exception {
        MockMvc app = aplicacao("document.read");
        assertThat(executar(app, sessao(get("/api/v1/documents?box=sent&recipientUnitId=" + DESTINO))).getStatus()).isEqualTo(200);
        assertThat(filtros.get().setorDestinoId()).isEqualTo(DESTINO);
        assertThat(filtros.get().setorOrigemId()).isNull();
        MockHttpServletResponse invalida = executar(app, sessao(get("/api/v1/documents?box=drafts&dateFrom=2026-08-29&dateTo=2026-08-28")));
        assertThat(invalida.getStatus()).isEqualTo(400);
        assertThat(AplicacaoTeste.json(invalida).get("error").asText()).isEqualTo("A data inicial não pode ser posterior à data final.");
    }

    @Test
    void criaRascunhoInternoVinculadoAoTipoEAoSetorDestinatario() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.create"), mutacao(post("/api/v1/documents"),
                rascunho(List.of(DESTINO), "Conteúdo institucional.")));
        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(criado.get().tipoDocumentalId()).isEqualTo(TIPO);
        assertThat(criado.get().enviarTodos()).isFalse();
        assertThat(criado.get().setoresDestinatarios()).containsExactly(DESTINO);
    }

    @Test
    void aceitaMaisDeUmSetorDestinatarioAoCriarEEditarORascunho() throws Exception {
        MockMvc app = aplicacao("document.create");
        assertThat(executar(app, mutacao(post("/api/v1/documents"), rascunho(List.of(DESTINO, OUTRO_DESTINO), "<p>Conteúdo</p>"))).getStatus()).isEqualTo(201);
        assertThat(criado.get().setoresDestinatarios()).containsExactly(DESTINO, OUTRO_DESTINO);
        assertThat(executar(app, mutacao(put("/api/v1/documents/" + UUID.randomUUID()), rascunho(List.of(OUTRO_DESTINO, DESTINO), "<p>Conteúdo</p>")))
                .getStatus()).isEqualTo(204);
        assertThat(atualizado.get().setoresDestinatarios()).hasSize(2);
    }

    @Test
    void rejeitaDocumentoSemDestinatarioOuSemConteudo() throws Exception {
        MockMvc app = aplicacao("document.create");
        assertThat(executar(app, mutacao(post("/api/v1/documents"), rascunho(List.of(), "<p>Conteúdo</p>"))).getStatus()).isEqualTo(400);
        assertThat(executar(app, mutacao(post("/api/v1/documents"), rascunho(List.of(DESTINO), ""))).getStatus()).isEqualTo(400);
        assertThat(criado.get()).isNull();
    }

    @Test
    void exigePermissaoPropriaDeEnvioERetornaANumeracaoReservada() throws Exception {
        String id = UUID.randomUUID().toString();
        MockHttpServletResponse resposta = executar(aplicacao("document.send"), mutacao(post("/api/v1/documents/" + id + "/send"), null));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).get("documentNumber").asText()).isEqualTo("1/2026");
        assertThat(enviado.get()).isEqualTo(id);
    }

    @Test
    void exigePermissaoDeAssinaturaERegistraCodigoDeValidacao() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.sign"), mutacao(post("/api/v1/documents/" + UUID.randomUUID() + "/sign"),
                Map.of("password", "SenhaCorreta@123!")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).get("validationCode").asText()).isEqualTo("ABCDEF1234567890");
    }

    @Test
    void recusaAssinaturaQuandoASenhaDeReautenticacaoEstaIncorreta() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.sign"), mutacao(post("/api/v1/documents/" + UUID.randomUUID() + "/sign"),
                Map.of("password", "SenhaIncorreta")));
        assertThat(resposta.getStatus()).isEqualTo(401);
        assertThat(AplicacaoTeste.json(resposta).get("error").asText()).isEqualTo("Não foi possível confirmar sua identidade.");
        // Senha de confirmação errada não encerra a sessão: o código permite à interface manter o usuário conectado.
        assertThat(AplicacaoTeste.json(resposta).get("code").asText()).isEqualTo("REAUTHENTICATION_FAILED");
        assertThat(eventoNegado.get().tipo()).isEqualTo(TipoEventoAutenticacao.ACESSO_NEGADO);
        assertThat(eventoNegado.get().metadados()).containsEntry("permission", "document.sign").containsEntry("reason", "REAUTHENTICATION_FAILED");
    }

    @Test
    void cancelaDocumentoEnviadoSomenteComPermissaoMotivoESenhaConfirmada() throws Exception {
        String id = UUID.randomUUID().toString();
        Map<String, Object> corpo = Map.of("reason", "Memorando enviado apenas para teste.", "password", "SenhaCorreta@123!");
        assertThat(executar(aplicacao("document.read", "document.send"), mutacao(post("/api/v1/documents/" + id + "/cancel"), corpo)).getStatus())
                .isEqualTo(403);
        MockMvc app = aplicacao("document.cancel");
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/cancel"), Map.of("reason", "curto", "password", "SenhaCorreta@123!")))
                .getStatus()).isEqualTo(400);
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/cancel"), Map.of("reason", "Memorando enviado apenas para teste.")))
                .getStatus()).isEqualTo(400);
        assertThat(documentoCancelado.get()).isNull();

        MockHttpServletResponse senhaIncorreta = executar(app, mutacao(post("/api/v1/documents/" + id + "/cancel"),
                Map.of("reason", "Memorando enviado apenas para teste.", "password", "SenhaIncorreta")));
        assertThat(senhaIncorreta.getStatus()).isEqualTo(401);
        assertThat(eventoNegado.get().metadados()).containsEntry("permission", "document.cancel");
        assertThat(documentoCancelado.get()).isNull();

        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/cancel"), corpo)).getStatus()).isEqualTo(204);
        assertThat(documentoCancelado.get()).isEqualTo(id + "|Memorando enviado apenas para teste.");
    }

    @Test
    void listaACaixaDeCancelados() throws Exception {
        assertThat(executar(aplicacao("document.read"), sessao(get("/api/v1/documents?box=cancelled"))).getStatus()).isEqualTo(200);
        assertThat(filtros.get().caixa()).isEqualTo("cancelled");
    }

    @Test
    void registraCienciaIndividualParaDestinatarioAutenticado() throws Exception {
        String id = UUID.randomUUID().toString();
        MockHttpServletResponse resposta = executar(aplicacao("document.read"), mutacao(post("/api/v1/documents/" + id + "/acknowledge"), null));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(ciente.get()).isEqualTo(id);
        assertThat(resposta.getContentAsString()).isEqualTo("{\"acknowledgedAt\":\"2026-08-31T12:00:00.000Z\"}");
    }

    @Test
    void criaRespostaVinculadaSomenteComPermissaoDeResponder() throws Exception {
        String id = UUID.randomUUID().toString();
        MockHttpServletResponse resposta = executar(aplicacao("document.respond"), mutacao(post("/api/v1/documents/" + id + "/reply"), null));
        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(respondido.get()).isEqualTo(id);
        assertThat(AplicacaoTeste.json(resposta).get("id").asText()).matches("^[0-9a-f-]{36}$");
    }

    @Test
    void naoRecebeMaisAnexosNosDocumentos() throws Exception {
        byte[] conteudo = "%PDF-1.4 conteúdo de teste".getBytes(StandardCharsets.UTF_8);
        MockHttpServletResponse resposta = executar(aplicacao("document.create", "document.read"), mutacao(post("/api/v1/documents/" + UUID.randomUUID() + "/attachments"), null)
                .contentType("application/pdf").header("X-File-Name", "Relatorio.pdf").content(conteudo));
        assertThat(resposta.getStatus()).isEqualTo(404);
    }

    @Test
    void validaAssinaturaPublicamenteSemExporOConteudo() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao(), get("/api/v1/document-validation/ABCDEF1234567890"));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).get("valid").asBoolean()).isTrue();
        assertThat(AplicacaoTeste.json(resposta).get("signerName").asText()).isEqualTo("Administrador");
        assertThat(AplicacaoTeste.json(resposta).has("content")).isFalse();
        // Todos os assinantes aparecem no validador, sem o código de validação das demais assinaturas.
        var assinaturas = AplicacaoTeste.json(resposta).get("signatures");
        assertThat(assinaturas).hasSize(2);
        assertThat(assinaturas.get(1).get("signerName").asText()).isEqualTo("Servidora Convidada");
        assertThat(assinaturas.get(1).get("signerUnitName").asText()).isEqualTo("Gabinete");
        assertThat(assinaturas.get(1).get("current").asBoolean()).isFalse();
        assertThat(assinaturas.get(1).has("validationCode")).isFalse();
    }

    @Test
    void geraQrCodePublicoApenasParaAssinaturaExistente() throws Exception {
        MockMvc app = aplicacao();
        MockHttpServletResponse resposta = executar(app, get("/api/v1/document-validation/ABCDEF1234567890/qr"));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(resposta.getContentType()).isEqualTo("image/png");
        assertThat(resposta.getContentAsByteArray()).startsWith((byte) 137, (byte) 80, (byte) 78, (byte) 71, (byte) 13, (byte) 10, (byte) 26, (byte) 10);
        assertThat(executar(app, get("/api/v1/document-validation/0000000000000000/qr")).getStatus()).isEqualTo(404);
    }

    @Test
    void geraPdfSomenteParaUsuarioComAcessoDocumental() throws Exception {
        statusDetalhe = "SENT";
        MockHttpServletResponse resposta = executar(aplicacao("document.read"), sessao(get("/api/v1/documents/" + UUID.randomUUID() + "/pdf")));
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(resposta.getContentType()).isEqualTo("application/pdf");
        assertThat(new String(resposta.getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void bloqueiaAImpressaoDeRascunhoAindaNaoEnviadoENumerado() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.read"), sessao(get("/api/v1/documents/" + UUID.randomUUID() + "/pdf")));
        assertThat(resposta.getStatus()).isEqualTo(409);
        assertThat(AplicacaoTeste.json(resposta).get("error").asText()).isEqualTo("O documento somente pode ser impresso depois de enviado e numerado.");
    }

    @Test
    void solicitaAssinaturaAOutrosSetoresSomenteComPermissaoDeElaboracaoEOrigemValida() throws Exception {
        String id = UUID.randomUUID().toString();
        assertThat(executar(aplicacao("document.read"), mutacao(post("/api/v1/documents/" + id + "/signature-requests"), Map.of("unitIds", List.of(DESTINO))))
                .getStatus()).isEqualTo(403);
        MockMvc app = aplicacao("document.create");
        MockHttpServletRequestBuilder origemExterna = sessao(post("/api/v1/documents/" + id + "/signature-requests"))
                .header("Origin", "https://site-externo.invalid").contentType(MediaType.APPLICATION_JSON).content(Json.escrever(Map.of("unitIds", List.of(DESTINO))));
        assertThat(executar(app, origemExterna).getStatus()).isEqualTo(403);
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/signature-requests"), Map.of("unitIds", List.of()))).getStatus()).isEqualTo(400);
        assertThat(solicitados.get()).isNull();
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/signature-requests"), Map.of("unitIds", List.of(DESTINO)))).getStatus())
                .isEqualTo(201);
        assertThat(solicitados.get()).containsExactly(DESTINO);
    }

    @Test
    void cancelaSolicitacaoDeAssinaturaPendentePeloElaborador() throws Exception {
        String id = UUID.randomUUID().toString();
        String solicitacao = UUID.randomUUID().toString();
        MockMvc app = aplicacao("document.create");
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/signature-requests/nao-e-uuid/cancel"), null)).getStatus()).isEqualTo(400);
        assertThat(executar(app, mutacao(post("/api/v1/documents/" + id + "/signature-requests/" + solicitacao + "/cancel"), null)).getStatus()).isEqualTo(204);
        assertThat(cancelada.get()).isEqualTo(id + ":" + solicitacao);
    }

    @Test
    void listaDocumentosAguardandoAssinaturaDoSetorComFiltroDeOrigem() throws Exception {
        assertThat(executar(aplicacao("document.read"), sessao(get("/api/v1/documents?box=signatures&originUnitId=" + DESTINO + "&recipientUnitId=" + DESTINO)))
                .getStatus()).isEqualTo(200);
        assertThat(filtros.get().caixa()).isEqualTo("signatures");
        assertThat(filtros.get().setorOrigemId()).isEqualTo(DESTINO);
        assertThat(filtros.get().setorDestinoId()).isNull();
        assertThat(filtros.get().atencao()).isNull();
    }

    @Test
    void serveOBrasaoRegistradoNoDocumentoSomenteComAcessoDeLeitura() throws Exception {
        String id = UUID.randomUUID().toString();
        assertThat(executar(aplicacao(), sessao(get("/api/v1/documents/" + id + "/crest"))).getStatus()).isEqualTo(403);
        assertThat(executar(aplicacao("document.read"), sessao(get("/api/v1/documents/" + id + "/crest"))).getStatus()).isEqualTo(404);
    }

    @Test
    void recusaCorpoAcimaDoLimitePermitido() throws Exception {
        MockHttpServletResponse resposta = executar(aplicacao("document.create"), mutacao(post("/api/v1/documents"), null)
                .contentType(MediaType.APPLICATION_JSON).content(new byte[1024 * 1024 + 1]));
        assertThat(resposta.getStatus()).isEqualTo(413);
    }
}
