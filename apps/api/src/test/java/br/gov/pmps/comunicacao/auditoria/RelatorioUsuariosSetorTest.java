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

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.SetorRelatorio;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.UsuarioSetor;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class RelatorioUsuariosSetorTest {

    private static final String SETOR_ATIVO = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private static final String OUTRO_SETOR = "1f409c67-dd80-41b9-b875-c622e4b68cd8";
    private final AtomicReference<String> setorConsultado = new AtomicReference<>();

    private static UsuarioSetor usuario(String nome, boolean contaAtiva, String situacaoConta, boolean vinculoAtivo) {
        return new UsuarioSetor(UUID.randomUUID().toString(), nome, nome.toLowerCase().replace(' ', '.'), "Analista", "USER", contaAtiva, situacaoConta,
                false, vinculoAtivo, vinculoAtivo, Instant.parse("2026-01-10T12:00:00Z"), Instant.parse("2026-02-10T12:00:00Z"), "Gestora",
                null, List.of("document.read", "document.sign"));
    }

    private MockMvc aplicacao(boolean permitido) {
        RepositorioAuditoria repositorio = Falso.de(RepositorioAuditoria.class)
                .quando("listarSetores", a -> List.of(new SetorRelatorio(SETOR_ATIVO, "Gabinete", "GAB", "Administração", true),
                        new SetorRelatorio(OUTRO_SETOR, "Protocolo", "PRO", "Administração", false)))
                .quando("buscarSetor", a -> OUTRO_SETOR.equals(a[0]) ? new SetorRelatorio(OUTRO_SETOR, "Protocolo", "PRO", "Administração", false) : null)
                .quando("listarUsuariosDoSetor", a -> {
                    setorConsultado.set((String) a[0]);
                    return List.of(usuario("Ana Ativa", true, "ACTIVE", true), usuario("Bruno Desvinculado", true, "ACTIVE", false),
                            usuario("Carla Bloqueada", true, "BLOCKED", true), usuario("Davi Inativo", false, "INACTIVE", false));
                })
                .criar();
        return AplicacaoTeste.padrao()
                .autenticacao(AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(UUID.randomUUID().toString(), SETOR_ATIVO, TipoUsuario.ADMINISTRADOR, true)).criar())
                .autorizacao(permitido ? AplicacaoTeste.permissoes("audit.read") : AplicacaoTeste.permissoes())
                .auditoria(repositorio)
                .montar();
    }

    private static MockHttpServletResponse consultar(MockMvc app, String url) throws Exception {
        return app.perform(get(url).cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO))).andReturn().getResponse();
    }

    @Test
    void exigeAPermissaoDeAuditoria() throws Exception {
        MockMvc app = aplicacao(false);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users/units").getStatus()).isEqualTo(403);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR).getStatus()).isEqualTo(403);
    }

    @Test
    void emiteORelatorioDeQualquerSetorComTotaisEMotivos() throws Exception {
        MockHttpServletResponse resposta = consultar(aplicacao(true), "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR);
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(setorConsultado.get()).isEqualTo(OUTRO_SETOR);
        JsonNode corpo = AplicacaoTeste.json(resposta);
        assertThat(corpo.get("unit").get("name").asText()).isEqualTo("Protocolo");
        assertThat(corpo.get("totals").get("total").asInt()).isEqualTo(4);
        assertThat(corpo.get("totals").get("active").asInt()).isEqualTo(1);
        assertThat(corpo.get("totals").get("inactive").asInt()).isEqualTo(3);
        assertThat(corpo.get("items")).hasSize(4);
        assertThat(corpo.get("items").get(1).get("inactiveReason").asText()).isEqualTo("Vínculo inativo");
        assertThat(corpo.get("items").get(2).get("inactiveReason").asText()).isEqualTo("Conta bloqueada");
        assertThat(corpo.get("items").get(3).get("inactiveReason").asText()).isEqualTo("Vínculo inativo; Conta inativa");
        assertThat(resposta.getContentAsString(StandardCharsets.UTF_8)).doesNotContainIgnoringCase("cpf");
    }

    @Test
    void filtraAtivosOuInativosMantendoOsTotaisDoSetor() throws Exception {
        MockMvc app = aplicacao(true);
        JsonNode ativos = AplicacaoTeste.json(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR + "&situation=active"));
        assertThat(ativos.get("items")).hasSize(1);
        assertThat(ativos.get("items").get(0).get("situation").asText()).isEqualTo("ACTIVE");
        JsonNode inativos = AplicacaoTeste.json(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR + "&situation=inactive"));
        assertThat(inativos.get("items")).hasSize(3);
        assertThat(inativos.get("totals").get("total").asInt()).isEqualTo(4);
    }

    @Test
    void validaOsParametrosEInformaSetorInexistente() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users").getStatus()).isEqualTo(400);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR + "&situation=todos").getStatus()).isEqualTo(400);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + OUTRO_SETOR + "&extra=1").getStatus()).isEqualTo(400);
        assertThat(consultar(app, "/api/v1/audit-reports/unit-users?unitId=" + UUID.randomUUID()).getStatus()).isEqualTo(404);
    }

    @Test
    void listaTodosOsSetoresEExportaCsvSemCpf() throws Exception {
        MockMvc app = aplicacao(true);
        JsonNode setores = AplicacaoTeste.json(consultar(app, "/api/v1/audit-reports/unit-users/units"));
        assertThat(setores).hasSize(2);
        MockHttpServletResponse csv = consultar(app, "/api/v1/audit-reports/unit-users.csv?unitId=" + OUTRO_SETOR + "&situation=inactive");
        assertThat(csv.getStatus()).isEqualTo(200);
        assertThat(csv.getHeader("Content-Disposition")).contains("USUARIOS-PRO.csv");
        String conteudo = csv.getContentAsString(StandardCharsets.UTF_8);
        assertThat(conteudo).contains("\"Somente inativos\"").contains("\"Carla Bloqueada\"").contains("\"Conta bloqueada\"")
                .contains("\"document.read, document.sign\"").doesNotContain("Ana Ativa").doesNotContainIgnoringCase("cpf");
    }
}
