package br.gov.pmps.comunicacao.organizacao;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.type.TypeReference;

import br.gov.pmps.comunicacao.autenticacao.SituacaoConta;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema;
import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema.PermissaoSistema;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GravadorAuditoria;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Criado;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSecretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSetor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosUsuario;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.EstruturaOrganizacional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Instituicao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.MarcaInstitucional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Permissao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PermissaoConcedida;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PoliticaRetencao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Secretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Setor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.UsuarioCriado;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.UsuarioOrganizacao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Vinculo;

public class RepositorioOrganizacaoJdbc implements RepositorioOrganizacao {

    /** Identificador fixo usado como recurso nos eventos de auditoria das configurações institucionais. */
    private static final String RECURSO_INSTITUICAO = "00000000-0000-0000-0000-000000000001";

    private final JdbcClient banco;
    private final TransactionTemplate transacao;
    private final GravadorAuditoria auditoria;

    public RepositorioOrganizacaoJdbc(JdbcClient banco, TransactionTemplate transacao) {
        this.banco = banco;
        this.transacao = transacao;
        this.auditoria = new GravadorAuditoria(banco);
    }

    @Override
    public EstruturaOrganizacional listar() {
        List<Secretaria> secretarias = banco.sql("select id, name, street, number, complement, district, postal_code, phone, active from secretariats order by name")
                .query((l, n) -> new Secretaria(l.getString("id"), l.getString("name"), l.getString("street"), l.getString("number"),
                        l.getString("complement"), l.getString("district"), l.getString("postal_code"), l.getString("phone"), l.getBoolean("active")))
                .list();
        List<Setor> setores = banco.sql("select id, secretariat_id, name, acronym, active, read_only from units order by name")
                .query((l, n) -> new Setor(l.getString("id"), l.getString("secretariat_id"), l.getString("name"), l.getString("acronym"),
                        l.getBoolean("active"), l.getBoolean("read_only")))
                .list();
        List<UsuarioOrganizacao> usuarios = banco.sql("""
                select id, name, login, email, registration, job_title, active, type::text as type, status::text as status
                from users order by name
                """)
                .query((l, n) -> new UsuarioOrganizacao(l.getString("id"), l.getString("name"), l.getString("login"), l.getString("email"),
                        l.getString("registration"), l.getString("job_title"), l.getBoolean("active"), TipoUsuario.doCodigo(l.getString("type")),
                        SituacaoConta.doCodigo(l.getString("status"))))
                .list();
        List<Vinculo> vinculos = banco.sql("select user_id, unit_id, is_default, active from user_units")
                .query((l, n) -> new Vinculo(l.getString("user_id"), l.getString("unit_id"), l.getBoolean("is_default"), l.getBoolean("active")))
                .list();
        Map<String, String> idsPermissoes = new HashMap<>();
        banco.sql("select id, code from permissions").query((l, n) -> idsPermissoes.put(l.getString("code"), l.getString("id"))).list();
        // A ordem e os rótulos seguem o catálogo em código; só entram permissões já sincronizadas no banco.
        List<Permissao> permissoes = CatalogoRbacSistema.PERMISSOES.stream()
                .filter(item -> idsPermissoes.containsKey(item.codigo()))
                .map(item -> new Permissao(idsPermissoes.get(item.codigo()), item.codigo(), item.categoria(), item.nome(), item.descricao(),
                        item.basica(), item.administrativa()))
                .toList();
        List<PermissaoConcedida> concessoes = banco.sql("""
                select uup.user_id, uup.unit_id, p.code from user_unit_permissions uup inner join permissions p on p.id = uup.permission_id
                """)
                .query((l, n) -> new PermissaoConcedida(l.getString("user_id"), l.getString("unit_id"), l.getString("code")))
                .list();
        Instituicao instituicao = banco.sql("""
                select legal_name, tax_id, street, number, complement, district, city, state, state_name, postal_code, phone, emails::text as emails,
                       site, crest_file_name, crest_mime_type
                from institution_settings where id = 'default'
                """)
                .query((l, n) -> new Instituicao(l.getString("legal_name"), l.getString("tax_id"), l.getString("street"), l.getString("number"),
                        l.getString("complement"), l.getString("district"), l.getString("city"), l.getString("state"), l.getString("state_name"), l.getString("postal_code"),
                        l.getString("phone"), lerEmails(l.getString("emails")), l.getString("site"), l.getString("crest_file_name"),
                        l.getString("crest_mime_type")))
                .optional()
                .orElse(null);
        PoliticaRetencao politica = banco.sql("""
                select status, document_retention_years, audit_retention_years, authentication_retention_days, session_retention_days,
                       backup_retention_days, legal_basis, effective_from
                from retention_policies where id = 'default'
                """)
                .query((l, n) -> new PoliticaRetencao(l.getString("status"), (Integer) l.getObject("document_retention_years"),
                        (Integer) l.getObject("audit_retention_years"), (Integer) l.getObject("authentication_retention_days"),
                        (Integer) l.getObject("session_retention_days"), (Integer) l.getObject("backup_retention_days"),
                        l.getString("legal_basis"), Tempo.ler(l, "effective_from")))
                .optional()
                .orElse(null);
        return new EstruturaOrganizacional(secretarias, setores, usuarios, vinculos, permissoes, concessoes, instituicao, politica);
    }

    private static List<String> lerEmails(String json) {
        try {
            return Json.getInstance().readValue(json, new TypeReference<List<String>>() { });
        } catch (Exception erro) {
            return List.of();
        }
    }

    @Override
    public MarcaInstitucional obterMarca() {
        return banco.sql("select legal_name, state_name, crest_file_name, crest_mime_type from institution_settings where id = 'default'")
                .query((l, n) -> new MarcaInstitucional(l.getString("legal_name"), l.getString("state_name"), l.getString("crest_file_name"),
                        l.getString("crest_mime_type")))
                .optional()
                .orElse(MarcaInstitucional.padrao());
    }

    @Override
    public void atualizarInstituicao(Instituicao dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            banco.sql("""
                    insert into institution_settings (id, legal_name, tax_id, street, number, complement, district, city, state, state_name,
                                                      postal_code, phone, emails, site, updated_by_user_id)
                    values ('default', :razao, :cnpj, :logradouro, :numero, :complemento, :bairro, :cidade, :uf, :estado, :cep, :telefone,
                            :emails::jsonb, :site, :usuario::uuid)
                    on conflict (id) do update set legal_name = excluded.legal_name, tax_id = excluded.tax_id, street = excluded.street,
                        number = excluded.number, complement = excluded.complement, district = excluded.district, city = excluded.city,
                        state = excluded.state, state_name = excluded.state_name, postal_code = excluded.postal_code, phone = excluded.phone, emails = excluded.emails,
                        site = excluded.site, updated_by_user_id = excluded.updated_by_user_id, updated_at = :agora
                    """)
                    .param("razao", dados.razaoSocial())
                    .param("cnpj", dados.cnpj())
                    .param("logradouro", dados.logradouro())
                    .param("numero", dados.numero())
                    .param("complemento", dados.complemento())
                    .param("bairro", dados.bairro())
                    .param("cidade", dados.cidade())
                    .param("uf", dados.uf())
                    .param("estado", dados.nomeEstado())
                    .param("cep", dados.cep())
                    .param("telefone", dados.telefone())
                    .param("emails", Json.escrever(dados.emails()))
                    .param("site", dados.site())
                    .param("usuario", ator.usuarioId())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .update();
            auditoria.registrar(ator, "INSTITUTION_SETTINGS_UPDATED", "institution", RECURSO_INSTITUICAO,
                    Mapas.de("legalName", dados.razaoSocial(), "taxId", dados.cnpj()));
        });
    }

    @Override
    public void atualizarBrasao(String nomeArquivo, String tipoMime, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizadas = banco.sql("""
                    update institution_settings set crest_file_name = :arquivo, crest_mime_type = :tipo, updated_by_user_id = :usuario::uuid,
                        updated_at = :agora
                    where id = 'default'
                    """)
                    .param("arquivo", nomeArquivo)
                    .param("tipo", tipoMime)
                    .param("usuario", ator.usuarioId())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .update();
            if (atualizadas == 0) {
                throw FalhaNegocio.conflito("Salve primeiro as configurações gerais da instituição.");
            }
            auditoria.registrar(ator, "INSTITUTION_CREST_UPDATED", "institution", RECURSO_INSTITUICAO,
                    Mapas.de("mimeType", tipoMime, "fileName", nomeArquivo));
        });
    }

    @Override
    public void atualizarPoliticaRetencao(PoliticaRetencao dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            banco.sql("""
                    insert into retention_policies (id, status, document_retention_years, audit_retention_years, authentication_retention_days,
                        session_retention_days, backup_retention_days, legal_basis, effective_from, updated_by_user_id, automatic_deletion_enabled)
                    values ('default', :situacao, :documentos, :auditoria, :autenticacao, :sessoes, :backups, :fundamento, :vigencia,
                        :usuario::uuid, false)
                    on conflict (id) do update set status = excluded.status, document_retention_years = excluded.document_retention_years,
                        audit_retention_years = excluded.audit_retention_years,
                        authentication_retention_days = excluded.authentication_retention_days,
                        session_retention_days = excluded.session_retention_days, backup_retention_days = excluded.backup_retention_days,
                        legal_basis = excluded.legal_basis, effective_from = excluded.effective_from,
                        updated_by_user_id = excluded.updated_by_user_id, automatic_deletion_enabled = false, updated_at = :agora
                    """)
                    .param("situacao", dados.situacao())
                    .param("documentos", dados.anosDocumentos())
                    .param("auditoria", dados.anosAuditoria())
                    .param("autenticacao", dados.diasAutenticacao())
                    .param("sessoes", dados.diasSessoes())
                    .param("backups", dados.diasBackups())
                    .param("fundamento", dados.fundamentoLegal())
                    .param("vigencia", Tempo.sql(dados.vigenciaInicio()))
                    .param("usuario", ator.usuarioId())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .update();
            auditoria.registrar(ator, "RETENTION_POLICY_UPDATED", "retention_policy", RECURSO_INSTITUICAO, Mapas.de(
                    "status", dados.situacao(), "documentRetentionYears", dados.anosDocumentos(), "auditRetentionYears", dados.anosAuditoria(),
                    "authenticationRetentionDays", dados.diasAutenticacao(), "sessionRetentionDays", dados.diasSessoes(),
                    "backupRetentionDays", dados.diasBackups(), "automaticDeletionEnabled", false));
        });
    }

    @Override
    public Criado criarSecretaria(DadosSecretaria dados, Ator ator) {
        return transacao.execute(estado -> {
            Criado criada = banco.sql("""
                    insert into secretariats (name, street, number, complement, district, postal_code, phone)
                    values (:nome, :logradouro, :numero, :complemento, :bairro, :cep, :telefone) returning id, name
                    """)
                    .param("nome", dados.nome())
                    .param("logradouro", dados.logradouro())
                    .param("numero", dados.numero())
                    .param("complemento", dados.complemento())
                    .param("bairro", dados.bairro())
                    .param("cep", dados.cep())
                    .param("telefone", dados.telefone())
                    .query((l, n) -> new Criado(l.getString("id"), l.getString("name")))
                    .single();
            auditoria.registrar(ator, "SECRETARIAT_CREATED", "secretariat", criada.id(), Mapas.de("name", dados.nome(),
                    "addressDefined", dados.enderecoDefinido(), "phoneDefined", dados.telefone() != null));
            return criada;
        });
    }

    @Override
    public void atualizarSecretaria(String secretariaId, DadosSecretaria dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizadas = banco.sql("""
                    update secretariats set name = :nome, street = :logradouro, number = :numero, complement = :complemento, district = :bairro,
                        postal_code = :cep, phone = :telefone, active = :ativa, updated_at = :agora
                    where id = :id::uuid
                    """)
                    .param("nome", dados.nome())
                    .param("logradouro", dados.logradouro())
                    .param("numero", dados.numero())
                    .param("complemento", dados.complemento())
                    .param("bairro", dados.bairro())
                    .param("cep", dados.cep())
                    .param("telefone", dados.telefone())
                    .param("ativa", dados.ativa())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", secretariaId)
                    .update();
            if (atualizadas == 0) {
                throw FalhaNegocio.naoEncontrado("Secretaria não encontrada.");
            }
            auditoria.registrar(ator, "SECRETARIAT_UPDATED", "secretariat", secretariaId,
                    Mapas.de("active", dados.ativa(), "name", dados.nome(), "addressDefined", dados.enderecoDefinido(),
                            "phoneDefined", dados.telefone() != null));
        });
    }

    @Override
    public Criado criarSetor(DadosSetor dados, Ator ator) {
        return transacao.execute(estado -> {
            Criado criado = banco.sql("""
                    insert into units (secretariat_id, name, acronym)
                    values (:secretaria::uuid, :nome, :sigla) returning id, name
                    """)
                    .param("secretaria", dados.secretariaId())
                    .param("nome", dados.nome())
                    .param("sigla", dados.sigla())
                    .query((l, n) -> new Criado(l.getString("id"), l.getString("name")))
                    .single();
            auditoria.registrar(ator, "UNIT_CREATED", "unit", criado.id(),
                    Mapas.de("secretariatId", dados.secretariaId(), "name", dados.nome()));
            return criado;
        });
    }

    @Override
    public void atualizarSetor(String setorId, DadosSetor dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizados = banco.sql("""
                    update units set secretariat_id = :secretaria::uuid, name = :nome, acronym = :sigla,
                        active = :ativo, read_only = :leitura, updated_at = :agora
                    where id = :id::uuid
                    """)
                    .param("secretaria", dados.secretariaId())
                    .param("nome", dados.nome())
                    .param("sigla", dados.sigla())
                    .param("ativo", dados.ativo())
                    .param("leitura", dados.apenasLeitura())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", setorId)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Setor não encontrado.");
            }
            auditoria.registrar(ator, "UNIT_UPDATED", "unit", setorId, Mapas.de("secretariatId", dados.secretariaId(),
                    "active", dados.ativo(), "readOnly", dados.apenasLeitura(), "name", dados.nome()));
        });
    }

    @Override
    public UsuarioCriado criarUsuario(DadosUsuario dados, Ator ator) {
        return transacao.execute(estado -> {
            UsuarioCriado criado = banco.sql("""
                    insert into users (name, login, email, cpf, registration, job_title, active, type, status, password_hash, password_reset_required)
                    values (:nome, :login, :email, :cpf, :matricula, :cargo, :ativo, :tipo::user_type, 'ACTIVE', :hash, true)
                    returning id, name, email
                    """)
                    .param("nome", dados.nome())
                    .param("login", dados.login().toLowerCase(java.util.Locale.ROOT))
                    .param("email", dados.email() == null ? null : dados.email().toLowerCase(java.util.Locale.ROOT))
                    .param("cpf", dados.cpf())
                    .param("matricula", dados.matricula())
                    .param("cargo", dados.cargo())
                    .param("ativo", dados.ativo())
                    .param("tipo", dados.tipo().codigo())
                    .param("hash", dados.hashSenha())
                    .query((l, n) -> new UsuarioCriado(l.getString("id"), l.getString("name"), l.getString("email")))
                    .single();
            boolean administrador = dados.tipo() == TipoUsuario.ADMINISTRADOR;
            if (administrador) {
                banco.sql("""
                        insert into user_units (user_id, unit_id, is_default, active, status_changed_by_user_id)
                        values (:usuario::uuid, :setor::uuid, true, :ativo, :ator::uuid)
                        """)
                        .param("usuario", criado.id())
                        .param("setor", ator.setorId())
                        .param("ativo", dados.ativo())
                        .param("ator", ator.usuarioId())
                        .update();
                // Conta de Administrador: o vínculo recebe todas as permissões (ver concederIniciais).
                concederIniciais(criado.id(), ator.setorId(), ator);
            }
            // O CPF não é gravado na auditoria.
            auditoria.registrar(ator, "USER_CREATED", "user", criado.id(), Mapas.de("login", dados.login(), "active", dados.ativo(),
                    "type", dados.tipo().codigo(), "jobTitle", dados.cargo(), "initialUnitId", administrador ? ator.setorId() : null,
                    "passwordResetRequired", true));
            return criado;
        });
    }

    @Override
    public void atualizarUsuario(String usuarioId, DadosUsuario dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            record Atual(String tipo, boolean ativo) {
            }
            Atual atual = banco.sql("select type::text as type, active from users where id = :id::uuid")
                    .param("id", usuarioId)
                    .query((l, n) -> new Atual(l.getString("type"), l.getBoolean("active")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado("Usuário não encontrado."));
            banco.sql("""
                    update users set name = :nome, login = :login, email = :email, registration = :matricula, job_title = :cargo,
                        active = :ativo, type = :tipo::user_type, updated_at = :agora
                    where id = :id::uuid
                    """)
                    .param("nome", dados.nome())
                    .param("login", dados.login().toLowerCase(java.util.Locale.ROOT))
                    .param("email", dados.email() == null ? null : dados.email().toLowerCase(java.util.Locale.ROOT))
                    .param("matricula", dados.matricula())
                    .param("cargo", dados.cargo())
                    .param("ativo", dados.ativo())
                    .param("tipo", dados.tipo().codigo())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", usuarioId)
                    .update();
            List<String> retiradas = List.of();
            boolean promovido = !TipoUsuario.ADMINISTRADOR.codigo().equals(atual.tipo()) && dados.tipo() == TipoUsuario.ADMINISTRADOR;
            if (promovido) {
                // Promovido a Administrador: passa a ter todas as permissões em todos os vínculos.
                banco.sql("""
                        insert into user_unit_permissions (user_id, unit_id, permission_id, granted_by_user_id)
                        select uu.user_id, uu.unit_id, p.id, :ator::uuid from user_units uu cross join permissions p
                        where uu.user_id = :id::uuid
                        on conflict do nothing
                        """)
                        .param("id", usuarioId)
                        .param("ator", ator.usuarioId())
                        .update();
            }
            if (TipoUsuario.ADMINISTRADOR.codigo().equals(atual.tipo()) && dados.tipo() != TipoUsuario.ADMINISTRADOR) {
                // Permissões administrativas exigem conta de Administrador (com MFA): saem de todos os vínculos.
                List<String> administrativas = CatalogoRbacSistema.PERMISSOES.stream().filter(PermissaoSistema::administrativa)
                        .map(PermissaoSistema::codigo).toList();
                retiradas = banco.sql("""
                        delete from user_unit_permissions uup using permissions p
                        where uup.permission_id = p.id and uup.user_id = :id::uuid and p.code in (:codigos)
                        returning p.code
                        """)
                        .param("id", usuarioId)
                        .param("codigos", administrativas)
                        .query(String.class)
                        .list()
                        .stream().distinct().sorted().toList();
            }
            auditoria.registrar(ator, "USER_UPDATED", "user", usuarioId, Mapas.de("login", dados.login(), "active", dados.ativo(),
                    "type", dados.tipo().codigo(), "previousActive", atual.ativo(), "previousType", atual.tipo(), "jobTitle", dados.cargo(),
                    "revokedAdministrativePermissions", retiradas.isEmpty() ? null : retiradas, "grantedAllPermissions", promovido ? true : null));
        });
    }

    @Override
    public void redefinirSenhaUsuario(String usuarioId, String hashSenha, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizados = banco.sql("""
                    update users set password_hash = :hash, password_reset_required = true, updated_at = :agora where id = :id::uuid
                    """)
                    .param("hash", hashSenha)
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", usuarioId)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Usuário não encontrado.");
            }
            revogarSessoes(usuarioId);
            auditoria.registrar(ator, "USER_PASSWORD_RESET", "user", usuarioId, Mapas.de("sessionsRevoked", true, "passwordResetRequired", true));
        });
    }

    @Override
    public void redefinirMfaUsuario(String usuarioId, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizados = banco.sql("""
                    update users set mfa_enabled = false, mfa_secret_encrypted = null, updated_at = :agora
                    where id = :id::uuid and type = 'ADMIN'
                    """)
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", usuarioId)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Administrador não encontrado.");
            }
            revogarSessoes(usuarioId);
            auditoria.registrar(ator, "USER_MFA_RESET", "user", usuarioId, Mapas.de("sessionsRevoked", true, "reenrollmentRequired", true));
        });
    }

    @Override
    public void vincularUsuario(String usuarioId, String setorId, boolean padrao, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            if (padrao) {
                desmarcarOutrosPadroes(usuarioId, setorId);
            }
            boolean novoVinculo = banco.sql("select 1 from user_units where user_id = :usuario::uuid and unit_id = :setor::uuid")
                    .param("usuario", usuarioId)
                    .param("setor", setorId)
                    .query(Integer.class)
                    .optional()
                    .isEmpty();
            banco.sql("""
                    insert into user_units (user_id, unit_id, is_default, active, status_changed_by_user_id)
                    values (:usuario::uuid, :setor::uuid, :padrao, true, :ator::uuid)
                    on conflict (user_id, unit_id) do update set active = true, is_default = excluded.is_default,
                        status_changed_at = :agora, status_changed_by_user_id = excluded.status_changed_by_user_id
                    """)
                    .param("usuario", usuarioId)
                    .param("setor", setorId)
                    .param("padrao", padrao)
                    .param("ator", ator.usuarioId())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .update();
            if (novoVinculo) {
                // Privilégio mínimo: só as permissões básicas; reativar um vínculo mantém as permissões que ele já tinha.
                concederIniciais(usuarioId, setorId, ator);
            }
            auditoria.registrar(ator, "USER_UNIT_ASSIGNED", "user", usuarioId, Mapas.de("unitId", setorId, "isDefault", padrao,
                    "basicPermissionsGranted", novoVinculo));
        });
    }

    @Override
    public void atualizarVinculo(String usuarioId, String setorId, boolean padrao, boolean ativo, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            boolean novoPadrao = ativo && padrao;
            if (novoPadrao) {
                desmarcarOutrosPadroes(usuarioId, setorId);
            }
            int atualizados = banco.sql("""
                    update user_units set active = :ativo, is_default = :padrao, status_changed_at = :agora, status_changed_by_user_id = :ator::uuid
                    where user_id = :usuario::uuid and unit_id = :setor::uuid
                    """)
                    .param("ativo", ativo)
                    .param("padrao", novoPadrao)
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("ator", ator.usuarioId())
                    .param("usuario", usuarioId)
                    .param("setor", setorId)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Vínculo usuário-setor não encontrado.");
            }
            auditoria.registrar(ator, "USER_UNIT_UPDATED", "user", usuarioId, Mapas.de("unitId", setorId, "active", ativo, "isDefault", novoPadrao));
        });
    }

    @Override
    public void alterarSituacaoVinculo(String usuarioId, String setorId, boolean ativo, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizados = banco.sql("""
                    update user_units set active = :ativo, is_default = case when :ativo then is_default else false end,
                        status_changed_at = :agora, status_changed_by_user_id = :ator::uuid
                    where user_id = :usuario::uuid and unit_id = :setor::uuid
                    """)
                    .param("ativo", ativo)
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("ator", ator.usuarioId())
                    .param("usuario", usuarioId)
                    .param("setor", setorId)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Vínculo usuário-setor não encontrado.");
            }
            auditoria.registrar(ator, ativo ? "USER_UNIT_ACTIVATED" : "USER_UNIT_INACTIVATED", "user", usuarioId,
                    Mapas.de("unitId", setorId, "active", ativo));
        });
    }

    @Override
    public TipoUsuario obterTipoUsuario(String usuarioId) {
        return banco.sql("select type::text from users where id = :id::uuid")
                .param("id", usuarioId)
                .query(String.class)
                .optional()
                .map(TipoUsuario::doCodigo)
                .orElseThrow(() -> FalhaNegocio.naoEncontrado("Usuário não encontrado."));
    }

    @Override
    public void definirPermissao(String usuarioId, String setorId, String codigoPermissao, boolean concedida, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            boolean vinculado = banco.sql("select 1 from user_units where user_id = :usuario::uuid and unit_id = :setor::uuid")
                    .param("usuario", usuarioId)
                    .param("setor", setorId)
                    .query(Integer.class)
                    .optional()
                    .isPresent();
            if (!vinculado) {
                throw FalhaNegocio.naoEncontrado("O usuário não possui vínculo com o setor.");
            }
            String permissaoId = banco.sql("select id from permissions where code = :codigo")
                    .param("codigo", codigoPermissao)
                    .query(String.class)
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado("Permissão não encontrada."));
            int alterados = concedida
                    ? banco.sql("""
                            insert into user_unit_permissions (user_id, unit_id, permission_id, granted_by_user_id)
                            values (:usuario::uuid, :setor::uuid, :permissao::uuid, :ator::uuid) on conflict do nothing
                            """)
                            .param("usuario", usuarioId)
                            .param("setor", setorId)
                            .param("permissao", permissaoId)
                            .param("ator", ator.usuarioId())
                            .update()
                    : banco.sql("""
                            delete from user_unit_permissions
                            where user_id = :usuario::uuid and unit_id = :setor::uuid and permission_id = :permissao::uuid
                            """)
                            .param("usuario", usuarioId)
                            .param("setor", setorId)
                            .param("permissao", permissaoId)
                            .update();
            if (alterados > 0) {
                auditoria.registrar(ator, concedida ? "USER_UNIT_PERMISSION_GRANTED" : "USER_UNIT_PERMISSION_REVOKED", "user", usuarioId,
                        Mapas.de("unitId", setorId, "permission", codigoPermissao));
            }
        });
    }

    /**
     * Permissões iniciais do vínculo: contas comuns recebem só as básicas (privilégio mínimo); contas de Administrador
     * (MFA obrigatório) recebem todas e podem depois retirar as que não usam.
     */
    private void concederIniciais(String usuarioId, String setorId, Ator ator) {
        banco.sql("""
                insert into user_unit_permissions (user_id, unit_id, permission_id, granted_by_user_id)
                select :usuario::uuid, :setor::uuid, p.id, :ator::uuid from permissions p
                where p.code in (:codigos)
                   or exists (select 1 from users u where u.id = :usuario::uuid and u.type = 'ADMIN')
                on conflict do nothing
                """)
                .param("usuario", usuarioId)
                .param("setor", setorId)
                .param("ator", ator.usuarioId())
                .param("codigos", CatalogoRbacSistema.basicas())
                .update();
    }

    private void desmarcarOutrosPadroes(String usuarioId, String setorId) {
        banco.sql("update user_units set is_default = false where user_id = :usuario::uuid and unit_id <> :setor::uuid")
                .param("usuario", usuarioId)
                .param("setor", setorId)
                .update();
    }

    private void revogarSessoes(String usuarioId) {
        banco.sql("update sessions set revoked_at = :agora where user_id = :usuario::uuid and revoked_at is null")
                .param("agora", Tempo.sql(Tempo.agora()))
                .param("usuario", usuarioId)
                .update();
    }
}
