package br.gov.pmps.comunicacao.organizacao;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import br.gov.pmps.comunicacao.autenticacao.SituacaoConta;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;

/** Registros do módulo organizacional. Os nomes JSON seguem o contrato da interface web. */
public final class ModelosOrganizacao {

    private ModelosOrganizacao() {
    }

    /** Endereço e telefone opcionais: sem eles, o rodapé dos documentos usa os da prefeitura. */
    public record Secretaria(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("street") String logradouro,
            @JsonProperty("number") String numero,
            @JsonProperty("complement") String complemento,
            @JsonProperty("district") String bairro,
            @JsonProperty("postalCode") String cep,
            @JsonProperty("phone") String telefone,
            @JsonProperty("active") boolean ativa) {
    }

    public record Setor(
            @JsonProperty("id") String id,
            @JsonProperty("secretariatId") String secretariaId,
            @JsonProperty("name") String nome,
            @JsonProperty("acronym") String sigla,
            @JsonProperty("active") boolean ativo,
            @JsonProperty("readOnly") boolean apenasLeitura) {
    }

    /** Usuário na listagem organizacional: o CPF nunca é devolvido. */
    public record UsuarioOrganizacao(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("login") String login,
            @JsonProperty("email") String email,
            @JsonProperty("registration") String matricula,
            @JsonProperty("jobTitle") String cargo,
            @JsonProperty("active") boolean ativo,
            @JsonProperty("type") TipoUsuario tipo,
            @JsonProperty("status") SituacaoConta situacao) {
    }

    public record Vinculo(
            @JsonProperty("userId") String usuarioId,
            @JsonProperty("unitId") String setorId,
            @JsonProperty("isDefault") boolean padrao,
            @JsonProperty("active") boolean ativo) {
    }

    /** Permissão do catálogo, com a funcionalidade a que se refere. */
    public record Permissao(
            @JsonProperty("id") String id,
            @JsonProperty("code") String codigo,
            @JsonProperty("category") String categoria,
            @JsonProperty("name") String nome,
            @JsonProperty("description") String descricao,
            @JsonProperty("basic") boolean basica,
            @JsonProperty("administrative") boolean administrativa) {
    }

    /** Permissão concedida diretamente a um vínculo usuário-setor. */
    public record PermissaoConcedida(
            @JsonProperty("userId") String usuarioId,
            @JsonProperty("unitId") String setorId,
            @JsonProperty("permissionCode") String codigo) {
    }

    public record Instituicao(
            @JsonProperty("legalName") String razaoSocial,
            @JsonProperty("taxId") String cnpj,
            @JsonProperty("street") String logradouro,
            @JsonProperty("number") String numero,
            @JsonProperty("complement") @JsonInclude(JsonInclude.Include.NON_NULL) String complemento,
            @JsonProperty("district") String bairro,
            @JsonProperty("city") String cidade,
            @JsonProperty("state") String uf,
            @JsonProperty("stateName") String nomeEstado,
            @JsonProperty("postalCode") String cep,
            @JsonProperty("phone") String telefone,
            @JsonProperty("emails") List<String> emails,
            @JsonProperty("site") @JsonInclude(JsonInclude.Include.NON_NULL) String site,
            @JsonProperty("crestFileName") String arquivoBrasao,
            @JsonProperty("crestMimeType") String tipoBrasao) {
    }

    /** Política de retenção: a exclusão automática permanece sempre desabilitada. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PoliticaRetencao(
            @JsonProperty("status") String situacao,
            @JsonProperty("documentRetentionYears") Integer anosDocumentos,
            @JsonProperty("auditRetentionYears") Integer anosAuditoria,
            @JsonProperty("authenticationRetentionDays") Integer diasAutenticacao,
            @JsonProperty("sessionRetentionDays") Integer diasSessoes,
            @JsonProperty("backupRetentionDays") Integer diasBackups,
            @JsonProperty("legalBasis") String fundamentoLegal,
            @JsonProperty("effectiveFrom") Instant vigenciaInicio) {

        @JsonProperty("automaticDeletionEnabled")
        public boolean exclusaoAutomatica() {
            return false;
        }
    }

    public record EstruturaOrganizacional(
            @JsonProperty("secretariats") List<Secretaria> secretarias,
            @JsonProperty("units") List<Setor> setores,
            @JsonProperty("users") List<UsuarioOrganizacao> usuarios,
            @JsonProperty("memberships") List<Vinculo> vinculos,
            @JsonProperty("permissions") List<Permissao> permissoes,
            @JsonProperty("permissionGrants") List<PermissaoConcedida> concessoes,
            @JsonProperty("institution") @JsonInclude(JsonInclude.Include.ALWAYS) Instituicao instituicao,
            @JsonProperty("retentionPolicy") @JsonInclude(JsonInclude.Include.ALWAYS) PoliticaRetencao politicaRetencao) {

        public static EstruturaOrganizacional vazia() {
            return new EstruturaOrganizacional(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null, null);
        }
    }

    public record MarcaInstitucional(String razaoSocial, String nomeEstado, String arquivoBrasao, String tipoBrasao) {
        public static MarcaInstitucional padrao() {
            return new MarcaInstitucional("Prefeitura Municipal de Paraíba do Sul", "Estado do Rio de Janeiro", null, null);
        }
    }

    public record Criado(@JsonProperty("id") String id, @JsonProperty("name") String nome) {
    }

    public record UsuarioCriado(@JsonProperty("id") String id, @JsonProperty("name") String nome, @JsonProperty("email") String email) {
    }

    /** Dados da secretaria; o endereço é todo nulo ou tem logradouro, número e bairro. */
    public record DadosSecretaria(String nome, String logradouro, String numero, String complemento, String bairro, String cep, String telefone,
            boolean ativa) {

        public boolean enderecoDefinido() {
            return logradouro != null;
        }
    }

    public record DadosSetor(String secretariaId, String nome, String sigla, boolean ativo, boolean apenasLeitura) {
    }

    /** Dados cadastrais do usuário; o CPF e o hash da senha só são usados na criação. */
    public record DadosUsuario(String nome, String login, String email, String cpf, String matricula, String cargo, boolean ativo,
            TipoUsuario tipo, String hashSenha) {
    }
}
