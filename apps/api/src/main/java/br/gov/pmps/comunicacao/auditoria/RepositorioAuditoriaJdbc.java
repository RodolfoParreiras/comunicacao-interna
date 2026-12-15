package br.gov.pmps.comunicacao.auditoria;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.EventoAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.FiltrosAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.PaginaAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.ResumoSeguranca;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.UsuarioSetor;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.SetorRelatorio;
import br.gov.pmps.comunicacao.comum.PadraoBusca;
import br.gov.pmps.comunicacao.comum.Tempo;

public class RepositorioAuditoriaJdbc implements RepositorioAuditoria {

    private final JdbcClient banco;

    public RepositorioAuditoriaJdbc(JdbcClient banco) {
        this.banco = banco;
    }

    @Override
    public PaginaAuditoria listar(FiltrosAuditoria filtros, String setorId) {
        return "authentication".equals(filtros.fonte()) ? listarAutenticacao(filtros, setorId) : listarAdministrativa(filtros, setorId);
    }

    private PaginaAuditoria listarAdministrativa(FiltrosAuditoria filtros, String setorId) {
        Map<String, Object> parametros = new HashMap<>();
        StringBuilder condicoes = new StringBuilder("ae.actor_unit_id = :setor::uuid");
        parametros.put("setor", setorId);
        if (filtros.busca() != null && !filtros.busca().isEmpty()) {
            condicoes.append(" and (u.name ilike :busca or u.login ilike :busca)");
            parametros.put("busca", PadraoBusca.contem(filtros.busca()));
        }
        if (filtros.acao() != null && !filtros.acao().isEmpty()) {
            condicoes.append(" and ae.action = :acao");
            parametros.put("acao", filtros.acao());
        }
        if (filtros.tipoRecurso() != null && !filtros.tipoRecurso().isEmpty()) {
            condicoes.append(" and ae.resource_type = :tipo");
            parametros.put("tipo", filtros.tipoRecurso());
        }
        periodo(condicoes, parametros, "ae.created_at", filtros);
        String origem = " from audit_events ae inner join users u on ae.actor_user_id = u.id where " + condicoes;
        List<EventoAuditoria> itens = banco.sql("select ae.id, u.name, u.login, ae.action, ae.resource_type, ae.resource_id, ae.created_at"
                + origem + " order by ae.created_at desc limit :limite offset :deslocamento")
                .params(parametros)
                .param("limite", filtros.tamanhoPagina())
                .param("deslocamento", (filtros.pagina() - 1) * filtros.tamanhoPagina())
                .query((l, n) -> new EventoAuditoria(l.getString("id"), "administrative", ModelosAuditoria.severidade(l.getString("action")),
                        l.getString("name"), l.getString("login"), l.getString("action"), l.getString("resource_type"), l.getString("resource_id"),
                        Tempo.ler(l, "created_at")))
                .list();
        long total = banco.sql("select count(*)" + origem).params(parametros).query(Long.class).single();
        return new PaginaAuditoria(itens, total, filtros.pagina(), filtros.tamanhoPagina());
    }

    private PaginaAuditoria listarAutenticacao(FiltrosAuditoria filtros, String setorId) {
        Map<String, Object> parametros = new HashMap<>();
        StringBuilder condicoes = new StringBuilder("uu.unit_id = :setor::uuid and uu.active");
        parametros.put("setor", setorId);
        if (filtros.busca() != null && !filtros.busca().isEmpty()) {
            condicoes.append(" and (u.name ilike :busca or u.login ilike :busca or ev.principal ilike :busca)");
            parametros.put("busca", PadraoBusca.contem(filtros.busca()));
        }
        if (filtros.acao() != null && !filtros.acao().isEmpty()) {
            condicoes.append(" and ev.type::text = :acao");
            parametros.put("acao", filtros.acao());
        }
        periodo(condicoes, parametros, "ev.created_at", filtros);
        String origem = " from authentication_events ev inner join users u on ev.user_id = u.id inner join user_units uu on uu.user_id = u.id where "
                + condicoes;
        List<EventoAuditoria> itens = banco.sql("select ev.id, u.name, u.login, ev.type::text as action, ev.user_id, ev.created_at"
                + origem + " order by ev.created_at desc limit :limite offset :deslocamento")
                .params(parametros)
                .param("limite", filtros.tamanhoPagina())
                .param("deslocamento", (filtros.pagina() - 1) * filtros.tamanhoPagina())
                .query((l, n) -> new EventoAuditoria(l.getString("id"), "authentication", ModelosAuditoria.severidade(l.getString("action")),
                        l.getString("name"), l.getString("login"), l.getString("action"), "authentication", l.getString("user_id"),
                        Tempo.ler(l, "created_at")))
                .list();
        long total = banco.sql("select count(*)" + origem).params(parametros).query(Long.class).single();
        return new PaginaAuditoria(itens, total, filtros.pagina(), filtros.tamanhoPagina());
    }

    private static void periodo(StringBuilder condicoes, Map<String, Object> parametros, String coluna, FiltrosAuditoria filtros) {
        if (filtros.dataInicial() != null) {
            condicoes.append(" and ").append(coluna).append(" >= :inicio");
            parametros.put("inicio", Tempo.sql(filtros.dataInicial()));
        }
        if (filtros.dataFinal() != null) {
            condicoes.append(" and ").append(coluna).append(" <= :fim");
            parametros.put("fim", Tempo.sql(filtros.dataFinal()));
        }
    }

    @Override
    public ResumoSeguranca resumoSeguranca(String setorId) {
        Instant desde = Tempo.agora().minus(Duration.ofHours(24));
        long falhas = contarAutenticacao(setorId, "LOGIN_FAILURE", desde);
        long negados = contarAutenticacao(setorId, "ACCESS_DENIED", desde);
        long alteracoes = banco.sql("""
                select count(*) from audit_events
                where actor_unit_id = :setor::uuid and action in ('USER_UNIT_PERMISSION_GRANTED', 'USER_UNIT_PERMISSION_REVOKED', 'USER_PERMISSION_OVERRIDE_CHANGED', 'USER_UNIT_ROLE_GRANTED')
                  and created_at >= :desde
                """)
                .param("setor", setorId)
                .param("desde", Tempo.sql(desde))
                .query(Long.class)
                .single();
        return new ResumoSeguranca(falhas, negados, alteracoes, negados + alteracoes);
    }

    private long contarAutenticacao(String setorId, String tipo, Instant desde) {
        return banco.sql("""
                select count(*) from authentication_events ev inner join user_units uu on ev.user_id = uu.user_id
                where uu.unit_id = :setor::uuid and uu.active and ev.type::text = :tipo and ev.created_at >= :desde
                """)
                .param("setor", setorId)
                .param("tipo", tipo)
                .param("desde", Tempo.sql(desde))
                .query(Long.class)
                .single();
    }

    @Override
    public List<SetorRelatorio> listarSetores() {
        return banco.sql("""
                select u.id, u.name, u.acronym, s.name as secretariat, u.active
                from units u inner join secretariats s on s.id = u.secretariat_id
                order by s.name, u.name
                """)
                .query((l, n) -> new SetorRelatorio(l.getString("id"), l.getString("name"), l.getString("acronym"), l.getString("secretariat"),
                        l.getBoolean("active")))
                .list();
    }

    @Override
    public SetorRelatorio buscarSetor(String setorId) {
        return banco.sql("""
                select u.id, u.name, u.acronym, s.name as secretariat, u.active
                from units u inner join secretariats s on s.id = u.secretariat_id
                where u.id = :setor::uuid
                """)
                .param("setor", setorId)
                .query((l, n) -> new SetorRelatorio(l.getString("id"), l.getString("name"), l.getString("acronym"), l.getString("secretariat"),
                        l.getBoolean("active")))
                .optional()
                .orElse(null);
    }

    @Override
    public List<UsuarioSetor> listarUsuariosDoSetor(String setorId) {
        return banco.sql("""
                select u.id, u.name, u.login, u.job_title, u.type::text as type, u.active as account_active, u.status::text as status,
                       u.mfa_enabled, uu.active as membership_active, uu.is_default, uu.created_at as linked_at, uu.status_changed_at,
                       alterou.name as changed_by,
                       (select max(ev.created_at) from authentication_events ev
                         where ev.user_id = u.id and ev.type::text = 'LOGIN_SUCCESS') as last_login,
                       coalesce((select string_agg(p.code, ',' order by p.code) from user_unit_permissions uup
                                 inner join permissions p on p.id = uup.permission_id
                                 where uup.user_id = uu.user_id and uup.unit_id = uu.unit_id), '') as permissions
                from user_units uu
                inner join users u on u.id = uu.user_id
                left join users alterou on alterou.id = uu.status_changed_by_user_id
                where uu.unit_id = :setor::uuid
                order by u.name
                """)
                .param("setor", setorId)
                .query((l, n) -> new UsuarioSetor(l.getString("id"), l.getString("name"), l.getString("login"), l.getString("job_title"),
                        l.getString("type"), l.getBoolean("account_active"), l.getString("status"), l.getBoolean("mfa_enabled"),
                        l.getBoolean("membership_active"), l.getBoolean("is_default"), Tempo.ler(l, "linked_at"), Tempo.ler(l, "status_changed_at"),
                        l.getString("changed_by"), Tempo.ler(l, "last_login"),
                        l.getString("permissions").isEmpty() ? List.of() : List.of(l.getString("permissions").split(","))))
                .list();
    }
}
