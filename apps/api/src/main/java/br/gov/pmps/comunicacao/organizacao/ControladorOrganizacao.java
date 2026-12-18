package br.gov.pmps.comunicacao.organizacao;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Validacao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSecretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSetor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosUsuario;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.EstruturaOrganizacional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Instituicao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.MarcaInstitucional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PoliticaRetencao;
import jakarta.servlet.http.HttpServletRequest;

/** Camada web da estrutura organizacional: autoriza, valida a entrada e delega as regras ao {@link ServicoOrganizacao}. */
@RestController
@RequestMapping("/api/v1")
public class ControladorOrganizacao {

    private static final Pattern LOGIN = Pattern.compile("^[a-z0-9]+\\.[a-z0-9]+$");
    private static final Set<String> TIPOS = Set.of("USER", "ADMIN");
    private static final String[] CAMPOS_USUARIO = { "name", "login", "email", "registration", "jobTitle", "active", "type" };
    private static final String[] CAMPOS_NOVO_USUARIO = { "name", "login", "email", "cpf", "registration", "jobTitle", "active", "type" };
    private static final String[] CAMPOS_SECRETARIA = { "name", "street", "number", "complement", "district", "postalCode", "phone" };
    private static final String[] CAMPOS_SECRETARIA_EDICAO = { "name", "street", "number", "complement", "district", "postalCode", "phone",
            "active" };
    private static final String INSTITUICAO = "institution.manage";
    private static final String SECRETARIAS = "secretariats.manage";
    private static final String SETORES = "units.manage";
    private static final String USUARIOS = "users.manage";
    private static final String VINCULOS = "memberships.manage";
    private static final String PERMISSOES = "permissions.manage";
    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private final ServicoOrganizacao organizacao;
    private final ControleAcesso acesso;

    public ControladorOrganizacao(ServicoOrganizacao organizacao, ControleAcesso acesso) {
        this.organizacao = organizacao;
        this.acesso = acesso;
    }

    @GetMapping("/institution/branding")
    public Map<String, Object> marca() {
        MarcaInstitucional marca = organizacao.obterMarca();
        return Mapas.de("legalName", marca.razaoSocial(), "stateName", marca.nomeEstado(), "crestUrl",
                marca.arquivoBrasao() != null ? "/api/v1/institution/crest" : null);
    }

    @GetMapping("/institution/crest")
    public ResponseEntity<byte[]> brasao() {
        ArquivoGerado brasao = organizacao.obterBrasao();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, brasao.tipoMime())
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=300")
                .body(brasao.conteudo());
    }

    @GetMapping("/organization")
    public EstruturaOrganizacional listar(HttpServletRequest requisicao) {
        // Qualquer permissão de Configurações dá acesso à estrutura (sem CPF), necessária às telas do módulo.
        acesso.exigirAlgumaPermissao(requisicao, CatalogoRbacSistema.CONFIGURACOES.toArray(String[]::new));
        return organizacao.listar();
    }

    @PutMapping(path = "/organization/institution", consumes = JSON)
    public ResponseEntity<Void> atualizarInstituicao(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, INSTITUICAO);
        Instituicao dados = Validacao.validar(() -> lerInstituicao(Validacao.objeto(corpo, "legalName", "taxId", "street", "number", "complement", "district", "city", "state",
                "postalCode", "phone", "emails", "site")), "Configurações institucionais inválidas.");
        organizacao.atualizarInstituicao(dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/institution/crest", consumes = { "image/png", "image/jpeg", "image/webp" })
    public ResponseEntity<Void> atualizarBrasao(@RequestBody(required = false) byte[] corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, INSTITUICAO);
        organizacao.atualizarBrasao(corpo, requisicao.getHeader(HttpHeaders.CONTENT_TYPE), ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/retention-policy", consumes = JSON)
    public ResponseEntity<Void> atualizarPoliticaRetencao(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, INSTITUICAO);
        PoliticaRetencao dados = Validacao.validar(() -> lerPoliticaRetencao(Validacao.objeto(corpo, "status", "documentRetentionYears", "auditRetentionYears",
                "authenticationRetentionDays", "sessionRetentionDays", "backupRetentionDays", "legalBasis", "effectiveFrom")),
                "Política de retenção inválida. Para ativá-la, preencha todos os prazos, fundamento e início da vigência.");
        organizacao.atualizarPoliticaRetencao(dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/users/{usuarioId}", consumes = JSON)
    public ResponseEntity<Void> atualizarUsuario(@PathVariable String usuarioId, @RequestBody(required = false) JsonNode corpo,
            HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, USUARIOS);
        DadosUsuario dados = Validacao.validar(() -> {
            Validacao.uuid(usuarioId);
            return lerUsuario(Validacao.objeto(corpo, CAMPOS_USUARIO), false);
        }, "Dados do usuário inválidos.");
        organizacao.atualizarUsuario(usuarioId, dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/organization/users/{usuarioId}/reset-password")
    public ResponseEntity<Void> redefinirSenha(@PathVariable String usuarioId, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, USUARIOS);
        exigirUsuario(usuarioId);
        organizacao.redefinirSenha(usuarioId, ator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/organization/users/{usuarioId}/reset-mfa")
    public ResponseEntity<Void> redefinirMfa(@PathVariable String usuarioId, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, USUARIOS);
        exigirUsuario(usuarioId);
        organizacao.redefinirMfa(usuarioId, ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/secretariats/{secretariaId}", consumes = JSON)
    public ResponseEntity<Void> atualizarSecretaria(@PathVariable String secretariaId, @RequestBody(required = false) JsonNode corpo,
            HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, SECRETARIAS);
        DadosSecretaria dados = Validacao.validar(() -> {
            Validacao.uuid(secretariaId);
            return lerSecretaria(Validacao.objeto(corpo, CAMPOS_SECRETARIA_EDICAO), true);
        }, "Dados da secretaria inválidos.");
        organizacao.atualizarSecretaria(secretariaId, dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/units/{setorId}", consumes = JSON)
    public ResponseEntity<Void> atualizarSetor(@PathVariable String setorId, @RequestBody(required = false) JsonNode corpo,
            HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, SETORES);
        DadosSetor dados = Validacao.validar(() -> {
            Validacao.uuid(setorId);
            return lerSetor(Validacao.objeto(corpo, "secretariatId", "name", "acronym", "active", "readOnly"), true);
        }, "Dados do setor inválidos.");
        organizacao.atualizarSetor(setorId, dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/organization/memberships", consumes = JSON)
    public ResponseEntity<Void> atualizarVinculo(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, VINCULOS);
        record Dados(String usuarioId, String setorId, boolean padrao, boolean ativo) {
        }
        Dados dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "userId", "unitId", "isDefault", "active");
            return new Dados(Validacao.texto(objeto, "userId").uuid().valor(), Validacao.texto(objeto, "unitId").uuid().valor(),
                    Validacao.logico(objeto, "isDefault", false), Validacao.logico(objeto, "active", null));
        }, "Dados do vínculo inválidos.");
        organizacao.atualizarVinculo(dados.usuarioId(), dados.setorId(), dados.padrao(), dados.ativo(), ator);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping(path = "/organization/memberships/status", consumes = JSON)
    public ResponseEntity<Void> alterarSituacaoVinculo(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, VINCULOS);
        record Dados(String usuarioId, String setorId, boolean ativo) {
        }
        Dados dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "userId", "unitId", "active");
            return new Dados(Validacao.texto(objeto, "userId").uuid().valor(), Validacao.texto(objeto, "unitId").uuid().valor(),
                    Validacao.logico(objeto, "active", null));
        }, "Vínculo ou status inválido.");
        organizacao.alterarSituacaoVinculo(dados.usuarioId(), dados.setorId(), dados.ativo(), ator);
        return ResponseEntity.noContent().build();
    }

    /** Concede (granted=true) ou retira uma permissão do vínculo de um usuário com o setor ativo. */
    @PutMapping(path = "/organization/user-permissions", consumes = JSON)
    public ResponseEntity<Void> definirPermissao(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, PERMISSOES);
        record Dados(String usuarioId, String setorId, String permissao, boolean concedida) {
        }
        Dados dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "userId", "unitId", "permissionCode", "granted");
            return new Dados(Validacao.texto(objeto, "userId").uuid().valor(), Validacao.texto(objeto, "unitId").uuid().valor(),
                    Validacao.texto(objeto, "permissionCode").entre(Set.copyOf(CatalogoRbacSistema.codigos())).valor(),
                    Validacao.logico(objeto, "granted", null));
        }, "Permissão inválida.");
        organizacao.definirPermissao(dados.usuarioId(), dados.setorId(), dados.permissao(), dados.concedida(), ator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/organization/secretariats", consumes = JSON)
    public ResponseEntity<Object> criarSecretaria(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        Ator ator = autorizarCadastro(requisicao, SECRETARIAS);
        DadosSecretaria dados = Validacao.validar(() -> lerSecretaria(Validacao.objeto(corpo, CAMPOS_SECRETARIA), false),
                "Dados cadastrais inválidos.");
        return ResponseEntity.status(201).body(organizacao.criarSecretaria(dados, ator));
    }

    @PostMapping(path = "/organization/units", consumes = JSON)
    public ResponseEntity<Object> criarSetor(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        Ator ator = autorizarCadastro(requisicao, SETORES);
        DadosSetor dados = Validacao.validar(() -> lerSetor(Validacao.objeto(corpo, "secretariatId", "name", "acronym"), false), "Dados cadastrais inválidos.");
        return ResponseEntity.status(201).body(organizacao.criarSetor(dados, ator));
    }

    @PostMapping(path = "/organization/users", consumes = JSON)
    public ResponseEntity<Object> criarUsuario(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        Ator ator = autorizarCadastro(requisicao, USUARIOS);
        DadosUsuario dados = Validacao.validar(() -> lerUsuario(Validacao.objeto(corpo, CAMPOS_NOVO_USUARIO), true), "Dados cadastrais inválidos.");
        return ResponseEntity.status(201).body(organizacao.criarUsuario(dados, ator));
    }

    @PostMapping(path = "/organization/memberships", consumes = JSON)
    public ResponseEntity<Object> vincular(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        Ator ator = autorizarCadastro(requisicao, VINCULOS);
        record Dados(String usuarioId, String setorId, boolean padrao) {
        }
        Dados dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "userId", "unitId", "isDefault");
            return new Dados(Validacao.texto(objeto, "userId").uuid().valor(), Validacao.texto(objeto, "unitId").uuid().valor(),
                    Validacao.logico(objeto, "isDefault", false));
        }, "Dados cadastrais inválidos.");
        organizacao.vincularUsuario(dados.usuarioId(), dados.setorId(), dados.padrao(), ator);
        return ResponseEntity.status(201).build();
    }

    private static void exigirUsuario(String usuarioId) {
        Validacao.validar(() -> Validacao.uuid(usuarioId), "Usuário inválido.");
    }

    private Ator autorizarCadastro(HttpServletRequest requisicao, String permissao) {
        acesso.exigirOrigem(requisicao);
        return acesso.exigirAtor(requisicao, permissao);
    }

    private static String nome(JsonNode objeto, String campo) {
        return Validacao.texto(objeto, campo).aparar().tamanho(2, 160).valor();
    }

    /**
     * Endereço opcional e completo: informado o logradouro, número e bairro são obrigatórios; sem logradouro, nenhum
     * outro campo de endereço é aceito. Telefone é opcional e independente.
     */
    private static DadosSecretaria lerSecretaria(JsonNode objeto, boolean edicao) {
        String nome = nome(objeto, "name");
        String logradouro = Validacao.texto(objeto, "street").opcional().aparar().tamanho(2, 160).valor();
        String numero = Validacao.texto(objeto, "number").opcional().aparar().tamanho(1, 20).valor();
        String complemento = Validacao.texto(objeto, "complement").opcional().aparar().maximo(120).valor();
        String bairro = Validacao.texto(objeto, "district").opcional().aparar().tamanho(2, 160).valor();
        String cep = Validacao.texto(objeto, "postalCode").opcional().transformar(valor -> valor.replaceAll("\\D", ""))
                .padrao(Pattern.compile("^\\d{8}$")).valor();
        String telefone = Validacao.texto(objeto, "phone").opcional().aparar().tamanho(8, 30).valor();
        if (logradouro == null) {
            Validacao.exigir(numero == null && complemento == null && bairro == null && cep == null);
        } else {
            Validacao.exigir(numero != null && bairro != null);
        }
        boolean ativa = edicao ? Validacao.logico(objeto, "active", null) : true;
        return new DadosSecretaria(nome, logradouro, numero, complemento, bairro, cep, telefone, ativa);
    }

    private static DadosSetor lerSetor(JsonNode objeto, boolean edicao) {
        String secretariaId = Validacao.texto(objeto, "secretariatId").uuid().valor();
        String nome = nome(objeto, "name");
        String sigla = Validacao.texto(objeto, "acronym").opcional().aparar().tamanho(2, 20).valor();
        boolean ativo = edicao ? Validacao.logico(objeto, "active", null) : true;
        boolean apenasLeitura = edicao && Validacao.logico(objeto, "readOnly", false);
        return new DadosSetor(secretariaId, nome, sigla, ativo, apenasLeitura);
    }

    private static DadosUsuario lerUsuario(JsonNode objeto, boolean criacao) {
        String nome = nome(objeto, "name");
        String login = Validacao.texto(objeto, "login").aparar().minusculo().padrao(LOGIN).maximo(80).valor();
        String email = Validacao.texto(objeto, "email").opcional().aparar().minusculo().email().maximo(254).valor();
        String cpf = criacao ? Validacao.texto(objeto, "cpf").transformar(Cpf::normalizar).exigir(Cpf::valido).valor() : null;
        String matricula = Validacao.texto(objeto, "registration").opcional().aparar().tamanho(1, 40).valor();
        String cargo = Validacao.texto(objeto, "jobTitle").aparar().tamanho(2, 120).valor();
        boolean ativo = Validacao.logico(objeto, "active", true);
        String tipo = Validacao.texto(objeto, "type").opcional().entre(TIPOS).padraoSeAusente("USER").valor();
        return new DadosUsuario(nome, login, email, cpf, matricula, cargo, ativo, TipoUsuario.doCodigo(tipo), null);
    }

    private static Instituicao lerInstituicao(JsonNode objeto) {
        List<String> emails = new ArrayList<>();
        for (JsonNode item : Validacao.lista(objeto, "emails", 1, 10)) {
            Validacao.exigir(item.isTextual());
            emails.add(Validacao.texto(item.textValue()).aparar().minusculo().email().maximo(254).valor());
        }
        // O nome do Estado do cabeçalho dos documentos é derivado da UF escolhida.
        String uf = Validacao.texto(objeto, "state").aparar().maiusculo().entre(UnidadeFederativa.siglas()).valor();
        return new Instituicao(
                nome(objeto, "legalName"),
                Validacao.texto(objeto, "taxId").transformar(Cnpj::normalizar).exigir(Cnpj::valido).valor(),
                nome(objeto, "street"),
                Validacao.texto(objeto, "number").aparar().tamanho(1, 20).valor(),
                Validacao.texto(objeto, "complement").opcional().aparar().maximo(120).valor(),
                nome(objeto, "district"),
                nome(objeto, "city"),
                uf,
                UnidadeFederativa.nomeEstado(uf),
                Validacao.texto(objeto, "postalCode").transformar(valor -> valor.replaceAll("\\D", "")).padrao(Pattern.compile("^\\d{8}$")).valor(),
                Validacao.texto(objeto, "phone").aparar().tamanho(8, 30).valor(),
                emails,
                Validacao.texto(objeto, "site").opcional().aparar().url().maximo(300).valor(),
                null,
                null);
    }

    private static PoliticaRetencao lerPoliticaRetencao(JsonNode objeto) {
        String situacao = Validacao.texto(objeto, "status").entre(Set.of("DRAFT", "ACTIVE")).valor();
        Integer documentos = Validacao.inteiro(objeto, "documentRetentionYears", 1, 100, false);
        Integer auditoria = Validacao.inteiro(objeto, "auditRetentionYears", 1, 100, false);
        Integer autenticacao = Validacao.inteiro(objeto, "authenticationRetentionDays", 30, 3650, false);
        Integer sessoes = Validacao.inteiro(objeto, "sessionRetentionDays", 1, 365, false);
        Integer backups = Validacao.inteiro(objeto, "backupRetentionDays", 7, 3650, false);
        String fundamento = Validacao.texto(objeto, "legalBasis").opcional().aparar().tamanho(3, 2000).valor();
        Instant vigencia = lerData(objeto.get("effectiveFrom"));
        // A política ativa exige todos os prazos, o fundamento e a vigência.
        Validacao.exigir("DRAFT".equals(situacao) || (documentos != null && auditoria != null && autenticacao != null && sessoes != null
                && backups != null && fundamento != null && !fundamento.isEmpty() && vigencia != null));
        return new PoliticaRetencao(situacao, documentos, auditoria, autenticacao, sessoes, backups, fundamento, vigencia);
    }

    private static Instant lerData(JsonNode valor) {
        if (valor == null) {
            return null;
        }
        Validacao.exigir(valor.isTextual() || valor.isNumber());
        if (valor.isNumber()) {
            return Instant.ofEpochMilli(valor.longValue());
        }
        String texto = valor.textValue();
        try {
            return texto.length() == 10 ? LocalDate.parse(texto).atStartOfDay().toInstant(ZoneOffset.UTC)
                    : java.time.OffsetDateTime.parse(texto).toInstant().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        } catch (Exception erro) {
            throw new Validacao.ErroValidacao();
        }
    }
}
