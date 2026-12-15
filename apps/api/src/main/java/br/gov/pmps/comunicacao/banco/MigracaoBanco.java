package br.gov.pmps.comunicacao.banco;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Aplica as migrações versionadas (Flyway) e sincroniza o catálogo RBAC antes de a API aceitar requisições.
 * Bancos criados pela versão anterior (Drizzle) são reconhecidos: as migrações já aplicadas lá viram a linha de
 * base do Flyway e somente as novas são executadas.
 */
public class MigracaoBanco {

    private static final Logger LOG = LoggerFactory.getLogger(MigracaoBanco.class);

    private final DataSource fonte;
    private final JdbcClient banco;
    private final TransactionTemplate transacao;

    public MigracaoBanco(DataSource fonte, JdbcClient banco, TransactionTemplate transacao) {
        this.fonte = fonte;
        this.banco = banco;
        this.transacao = transacao;
    }

    public void executar() {
        Integer aplicadasDrizzle = migracoesAnteriores();
        var configuracao = Flyway.configure().dataSource(fonte).locations("classpath:db/migration");
        if (aplicadasDrizzle != null && aplicadasDrizzle > 0) {
            LOG.info("Banco migrado pela versão anterior: linha de base do Flyway na versão {}.", aplicadasDrizzle);
            configuracao.baselineVersion(String.valueOf(aplicadasDrizzle)).baselineDescription("Migracoes anteriores (Drizzle)").load().baseline();
        }
        configuracao.load().migrate();
        CatalogoRbacSistema.sincronizar(banco, transacao);
        LOG.info("Migrações aplicadas com sucesso.");
    }

    /** Quantidade de migrações já registradas pelo Drizzle, quando o Flyway ainda não administra o banco. */
    private Integer migracoesAnteriores() {
        boolean flywayPresente = banco.sql("select to_regclass('public.flyway_schema_history') is not null").query(Boolean.class).single();
        boolean drizzlePresente = banco.sql("select to_regclass('drizzle.__drizzle_migrations') is not null").query(Boolean.class).single();
        if (flywayPresente || !drizzlePresente) {
            return null;
        }
        return banco.sql("select count(*)::int from drizzle.__drizzle_migrations").query(Integer.class).single();
    }
}
