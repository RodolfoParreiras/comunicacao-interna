package br.gov.pmps.comunicacao.organizacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Criado;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSecretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSetor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosUsuario;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.EstruturaOrganizacional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PoliticaRetencao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.UsuarioCriado;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import br.gov.pmps.comunicacao.suporte.Falso;
import jakarta.servlet.http.Cookie;

class OrganizacaoTest {

    private static final String GESTOR = "48986967-c611-4b49-bf39-a20bed047319";
    private static final String SETOR = "f6d08662-808a-40e9-8990-ff38fc28a85e";
    private static final String OUTRO_USUARIO = "ae61b5d2-b0bf-48de-8541-641b97801bc4";
    private static final String OUTRO_SETOR = "1f409c67-dd80-41b9-b875-c622e4b68cd8";
    private static final String SECRETARIA = "5ce9553f-8b23-4472-a946-3c83eefc701d";

    private final List<EventoAutenticacao> eventos = new ArrayList<>();
    private final AtomicReference<String> hashCriado = new AtomicReference<>();
    private final AtomicReference<DadosSecretaria> secretariaCriada = new AtomicReference<>();
    private final AtomicReference<String> senhaRedefinida = new AtomicReference<>();
    private final AtomicReference<String> mfaRedefinido = new AtomicReference<>();
    private final AtomicReference<PoliticaRetencao> politicaSalva = new AtomicReference<>();
    private final AtomicReference<String> permissaoDefinida = new AtomicReference<>();
    private TipoUsuario tipoAlvo;
    private RepositorioOrganizacao organizacao;

    @BeforeEach
    void preparar() {
        eventos.clear();
        tipoAlvo = TipoUsuario.USUARIO;
        organizacao = Falso.neutro(RepositorioOrganizacao.class)
                .quando("listar", a -> EstruturaOrganizacional.vazia())
                .quando("criarSecretaria", a -> {
                    secretariaCriada.set((DadosSecretaria) a[0]);
                    return new Criado(UUID.randomUUID().toString(), ((DadosSecretaria) a[0]).nome());
                })
                .quando("criarSetor", a -> new Criado(UUID.randomUUID().toString(), ((DadosSetor) a[0]).nome()))
                .quando("criarUsuario", a -> {
                    DadosUsuario dados = (DadosUsuario) a[0];
                    hashCriado.set(dados.hashSenha());
                    return new UsuarioCriado(UUID.randomUUID().toString(), dados.nome(), dados.email());
                })
                .quando("redefinirSenhaUsuario", a -> { senhaRedefinida.set((String) a[0]); return null; })
                .quando("redefinirMfaUsuario", a -> { mfaRedefinido.set((String) a[0]); return null; })
                .quando("atualizarPoliticaRetencao", a -> { politicaSalva.set((PoliticaRetencao) a[0]); return null; })
                .quando("obterTipoUsuario", a -> tipoAlvo)
                .quando("definirPermissao", a -> { permissaoDefinida.set(a[0] + ":" + a[1] + ":" + a[2] + ":" + a[3]); return null; })
                .criar();
    }

    private MockMvc aplicacao(boolean permitido) {
        var autenticacao = AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(GESTOR, SETOR, TipoUsuario.ADMINISTRADOR, true))
                .quando("registrarEvento", a -> { eventos.add((EventoAutenticacao) a[0]); return null; })
                .criar();
        return AplicacaoTeste.padrao().autenticacao(autenticacao)
                .autorizacao(permitido ? AplicacaoTeste.permissoes(CatalogoRbacSistema.CONFIGURACOES.toArray(String[]::new)) : AplicacaoTeste.permissoes())
                .organizacao(organizacao)
                .montar();
    }

    private static MockHttpServletRequestBuilder autenticada(MockHttpServletRequestBuilder requisicao, Object corpo) {
        requisicao.header("Origin", AplicacaoTeste.ORIGEM).cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO));
        if (corpo != null) {
            requisicao.contentType(MediaType.APPLICATION_JSON).content(Json.escrever(corpo));
        }
        return requisicao;
    }

    private static int status(MockMvc app, MockHttpServletRequestBuilder requisicao) throws Exception {
        return app.perform(requisicao).andReturn().getResponse().getStatus();
    }

    @Test
    void negaAcessoSemSessao() throws Exception {
        assertThat(status(aplicacao(true), get("/api/v1/organization"))).isEqualTo(401);
    }

    @Test
    void negaAcessoSemPermissaoERegistraOEvento() throws Exception {
        assertThat(status(aplicacao(false), autenticada(get("/api/v1/organization"), null))).isEqualTo(403);
        assertThat(eventos.getLast().tipo()).isEqualTo(TipoEventoAutenticacao.ACESSO_NEGADO);
    }

    @Test
    void permiteConsultaSomenteComSessaoEPermissao() throws Exception {
        MockHttpServletResponse resposta = aplicacao(true).perform(autenticada(get("/api/v1/organization"), null)).andReturn().getResponse();
        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(Json.getInstance().readTree(resposta.getContentAsString(StandardCharsets.UTF_8))).isEqualTo(Json.getInstance().readTree(
                "{\"secretariats\":[],\"units\":[],\"users\":[],\"memberships\":[],\"permissions\":[],\"permissionGrants\":[],"
                        + "\"institution\":null,\"retentionPolicy\":null}"));
    }

    @Test
    void permiteConsultarAEstruturaComQualquerPermissaoDeConfiguracoes() throws Exception {
        var autenticacao = AplicacaoTeste.autenticacaoCom(AplicacaoTeste.sessao(GESTOR, SETOR, TipoUsuario.ADMINISTRADOR, true)).criar();
        MockMvc app = AplicacaoTeste.padrao().autenticacao(autenticacao).autorizacao(AplicacaoTeste.permissoes("units.manage"))
                .organizacao(organizacao).montar();
        assertThat(status(app, autenticada(get("/api/v1/organization"), null))).isEqualTo(200);
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"), Map.of("name", "Secretaria de Obras")))).isEqualTo(403);
    }

    @Test
    void concedeERetiraPermissoesDiretasDoVinculo() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "reports.unit", "granted", true)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(OUTRO_USUARIO + ":" + SETOR + ":reports.unit:true");
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "document.sign", "granted", false)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(OUTRO_USUARIO + ":" + SETOR + ":document.sign:false");
    }

    @Test
    void recusaPermissaoInexistenteEPermiteGerenciarOutrosSetores() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "organization.manage", "granted", true)))).isEqualTo(400);
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "organization.manage", "granted", true)))).isEqualTo(400);
        assertThat(permissaoDefinida.get()).isNull();
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", OUTRO_SETOR, "permissionCode", "reports.unit", "granted", true)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(OUTRO_USUARIO + ":" + OUTRO_SETOR + ":reports.unit:true");
    }

    @Test
    void somenteAdministradorAlteraAsPropriasPermissoes() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", GESTOR, "unitId", SETOR, "permissionCode", "audit.read", "granted", false)))).isEqualTo(400);
        assertThat(permissaoDefinida.get()).isNull();
        tipoAlvo = TipoUsuario.ADMINISTRADOR;
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", GESTOR, "unitId", SETOR, "permissionCode", "permissions.manage", "granted", false)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(GESTOR + ":" + SETOR + ":permissions.manage:false");
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", GESTOR, "unitId", SETOR, "permissionCode", "audit.read", "granted", false)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(GESTOR + ":" + SETOR + ":audit.read:false");
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", GESTOR, "unitId", OUTRO_SETOR, "permissionCode", "permissions.manage", "granted", false)))).isEqualTo(204);
        assertThat(permissaoDefinida.get()).isEqualTo(GESTOR + ":" + OUTRO_SETOR + ":permissions.manage:false");
    }

    @Test
    void concedePermissaoAdministrativaSomenteAContaDeAdministrador() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "users.manage", "granted", true)))).isEqualTo(400);
        assertThat(permissaoDefinida.get()).isNull();
        tipoAlvo = TipoUsuario.ADMINISTRADOR;
        assertThat(status(app, autenticada(put("/api/v1/organization/user-permissions"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "permissionCode", "users.manage", "granted", true)))).isEqualTo(204);
    }

    @Test
    void naoExpoeMaisPerfisHerdados() throws Exception {
        assertThat(status(aplicacao(true), autenticada(post("/api/v1/organization/role-assignments"),
                Map.of("userId", OUTRO_USUARIO, "unitId", SETOR, "roleId", "92e71d65-6e19-4be9-8a1e-da0ed3a2727e")))).isEqualTo(404);
    }

    @Test
    void naoExpoeOperacaoDeExclusaoDeVinculo() throws Exception {
        assertThat(status(aplicacao(true), autenticada(delete("/api/v1/organization/memberships"), Map.of("userId", OUTRO_USUARIO, "unitId", SETOR))))
                .isEqualTo(404);
    }

    @Test
    void impedeQueOAdministradorInativeOProprioAcessoAtual() throws Exception {
        assertThat(status(aplicacao(true), autenticada(patch("/api/v1/organization/memberships/status"),
                Map.of("userId", GESTOR, "unitId", SETOR, "active", false)))).isEqualTo(400);
    }

    @Test
    void cadastraSecretariaESetorSemDesignacaoDeSecretarioOuChefe() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"), Map.of("name", "Secretaria de Administração")))).isEqualTo(201);
        assertThat(status(app, autenticada(post("/api/v1/organization/units"),
                Map.of("secretariatId", SECRETARIA, "name", "Tecnologia da Informação", "acronym", "TI")))).isEqualTo(201);
        // Os campos de secretário e de chefe de setor foram removidos: enviá-los é rejeitado como campo desconhecido.
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"),
                Map.of("name", "Secretaria de Obras", "secretaryUserId", OUTRO_USUARIO)))).isEqualTo(400);
        assertThat(status(app, autenticada(post("/api/v1/organization/units"),
                Map.of("secretariatId", SECRETARIA, "name", "Protocolo", "responsibleUserId", OUTRO_USUARIO)))).isEqualTo(400);
    }

    @Test
    void cadastraEnderecoETelefoneOpcionaisDaSecretariaParaORodapeDosDocumentos() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"), Map.of("name", "Secretaria de Saúde",
                "street", " Rua Direita ", "number", "100", "complement", "Sala 2", "district", "Centro", "postalCode", "25850-000",
                "phone", "(24) 2263-0000")))).isEqualTo(201);
        assertThat(secretariaCriada.get()).isEqualTo(new DadosSecretaria("Secretaria de Saúde", "Rua Direita", "100", "Sala 2", "Centro",
                "25850000", "(24) 2263-0000", true));
        // Sem endereço: o rodapé usará o da prefeitura.
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"), Map.of("name", "Secretaria de Obras")))).isEqualTo(201);
        assertThat(secretariaCriada.get().enderecoDefinido()).isFalse();
        // Endereço incompleto ou campos de endereço sem logradouro são recusados.
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"),
                Map.of("name", "Secretaria de Educação", "street", "Rua Direita")))).isEqualTo(400);
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"),
                Map.of("name", "Secretaria de Educação", "district", "Centro")))).isEqualTo(400);
        assertThat(status(app, autenticada(post("/api/v1/organization/secretariats"), Map.of("name", "Secretaria de Educação",
                "street", "Rua Direita", "number", "1", "district", "Centro", "postalCode", "123")))).isEqualTo(400);
    }

    @Test
    void editaSecretariaSetorEVinculoSemExporExclusao() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/secretariats/" + SECRETARIA), Map.of("name", "Administração", "active", true))))
                .isEqualTo(204);
        assertThat(status(app, autenticada(put("/api/v1/organization/units/" + OUTRO_SETOR),
                Map.of("secretariatId", SECRETARIA, "name", "Tecnologia da Informação", "acronym", "TI", "active", true)))).isEqualTo(204);
        assertThat(status(app, autenticada(put("/api/v1/organization/memberships"),
                Map.of("userId", OUTRO_USUARIO, "unitId", OUTRO_SETOR, "isDefault", true, "active", true)))).isEqualTo(204);
    }

    @Test
    void validaOCadastroInstitucionalCompletoDoUsuario() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(post("/api/v1/organization/users"),
                Map.of("name", "Maria da Silva", "login", "maria.silva", "cpf", "529.982.247-25", "jobTitle", "Analista Administrativo")))).isEqualTo(201);
        assertThat(status(app, autenticada(post("/api/v1/organization/users"),
                Map.of("name", "Maria da Silva", "login", "maria.silva", "cpf", "111.111.111-11", "jobTitle", "Analista Administrativo")))).isEqualTo(400);
        assertThat(hashCriado.get()).startsWith("$argon2id$");
    }

    @Test
    void permiteEditarUsuarioEImpedeAPropriaDesativacaoAdministrativa() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/users/" + OUTRO_USUARIO),
                Map.of("name", "Maria da Silva", "login", "maria.silva", "jobTitle", "Analista Administrativo", "active", true, "type", "USER"))))
                .isEqualTo(204);
        assertThat(status(app, autenticada(put("/api/v1/organization/users/" + GESTOR),
                Map.of("name", "Gestor de Teste", "login", "gestor.teste", "jobTitle", "Administrador", "active", false, "type", "ADMIN"))))
                .isEqualTo(400);
    }

    @Test
    void redefineSenhaEMfaDeOutraContaSemPermitirAutorredefinicaoAdministrativa() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(post("/api/v1/organization/users/" + OUTRO_USUARIO + "/reset-password"), null))).isEqualTo(204);
        assertThat(status(app, autenticada(post("/api/v1/organization/users/" + OUTRO_USUARIO + "/reset-mfa"), null))).isEqualTo(204);
        assertThat(status(app, autenticada(post("/api/v1/organization/users/" + GESTOR + "/reset-mfa"), null))).isEqualTo(400);
        assertThat(senhaRedefinida.get()).isEqualTo(OUTRO_USUARIO);
        assertThat(mfaRedefinido.get()).isEqualTo(OUTRO_USUARIO);
    }

    @Test
    void salvaPoliticaDeRetencaoCompletaEMantemRascunhosIncompletos() throws Exception {
        MockMvc app = aplicacao(true);
        assertThat(status(app, autenticada(put("/api/v1/organization/retention-policy"), Map.of("status", "ACTIVE", "documentRetentionYears", 20,
                "auditRetentionYears", 10, "authenticationRetentionDays", 365, "sessionRetentionDays", 90, "backupRetentionDays", 30,
                "legalBasis", "Ato administrativo de homologação", "effectiveFrom", "2026-09-01T03:00:00.000Z")))).isEqualTo(204);
        assertThat(politicaSalva.get().situacao()).isEqualTo("ACTIVE");
        assertThat(politicaSalva.get().anosDocumentos()).isEqualTo(20);
        assertThat(politicaSalva.get().diasBackups()).isEqualTo(30);
        assertThat(status(app, autenticada(put("/api/v1/organization/retention-policy"), Map.of("status", "ACTIVE")))).isEqualTo(400);
        assertThat(status(app, autenticada(put("/api/v1/organization/retention-policy"), Map.of("status", "DRAFT")))).isEqualTo(204);
    }

    @Test
    void salvaConfiguracoesGeraisValidasDaInstituicao() throws Exception {
        Map<String, Object> dados = Map.ofEntries(Map.entry("legalName", "Prefeitura Municipal de Paraíba do Sul"), Map.entry("taxId", "11.222.333/0001-81"),
                Map.entry("street", "Rua Principal"), Map.entry("number", "1"), Map.entry("district", "Centro"), Map.entry("city", "Paraíba do Sul"),
                Map.entry("state", "RJ"), Map.entry("postalCode", "25850-000"), Map.entry("phone", "(24) 0000-0000"),
                Map.entry("emails", List.of("contato@pmps.gov.br")), Map.entry("site", "https://www.pmps.gov.br"));
        assertThat(status(aplicacao(true), autenticada(put("/api/v1/organization/institution"), dados))).isEqualTo(204);

        // A UF é uma das 27 unidades federativas; o nome do Estado não é enviado, é derivado dela.
        Map<String, Object> ufInexistente = new java.util.HashMap<>(dados);
        ufInexistente.put("state", "XX");
        assertThat(status(aplicacao(true), autenticada(put("/api/v1/organization/institution"), ufInexistente))).isEqualTo(400);
        Map<String, Object> comNomeEstado = new java.util.HashMap<>(dados);
        comNomeEstado.put("stateName", "Estado do Rio de Janeiro");
        assertThat(status(aplicacao(true), autenticada(put("/api/v1/organization/institution"), comNomeEstado))).isEqualTo(400);
        assertThat(UnidadeFederativa.nomeEstado("RJ")).isEqualTo("Estado do Rio de Janeiro");
        assertThat(UnidadeFederativa.siglas()).hasSize(27);
    }

    @Test
    void rejeitaConteudoDisfarcadoDeImagemNoUploadDoBrasao() throws Exception {
        MockHttpServletRequestBuilder requisicao = autenticada(put("/api/v1/organization/institution/crest"), null)
                .contentType("image/png").content("não é uma imagem".getBytes(StandardCharsets.UTF_8));
        assertThat(status(aplicacao(true), requisicao)).isEqualTo(400);
    }

    @Test
    void exigeOrigemOficialNasMutacoes() throws Exception {
        MockHttpServletRequestBuilder requisicao = put("/api/v1/organization/secretariats/" + SECRETARIA).header("Origin", "https://site-externo.invalid")
                .cookie(new Cookie("pmps_session", AplicacaoTeste.TOKEN_VALIDO)).contentType(MediaType.APPLICATION_JSON)
                .content(Json.escrever(Map.of("name", "Administração", "active", true)));
        assertThat(status(aplicacao(true), requisicao)).isEqualTo(403);
    }
}
