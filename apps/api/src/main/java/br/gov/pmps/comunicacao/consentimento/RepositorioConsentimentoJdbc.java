package br.gov.pmps.comunicacao.consentimento;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GravadorAuditoria;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.Aceito;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.TermoConsentimento;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.VersaoTermo;

public class RepositorioConsentimentoJdbc implements RepositorioConsentimento {

    private static final String VIGENTE = "(select max(version) from consent_terms)";

    /** O aceite fica registrado somente na trilha de auditoria (imutável). */
    private static final String ACEITE_AUDITADO = """
            exists (select 1 from audit_events ae where ae.action = 'CONSENT_TERM_ACCEPTED' and ae.resource_type = 'consent_term'
                    and ae.resource_id = t.id and ae.actor_user_id = :usuario::uuid)
            """;

    private final JdbcClient banco;
    private final TransactionTemplate transacao;
    private final GravadorAuditoria auditoria;

    public RepositorioConsentimentoJdbc(JdbcClient banco, TransactionTemplate transacao) {
        this.banco = banco;
        this.transacao = transacao;
        this.auditoria = new GravadorAuditoria(banco);
    }

    @Override
    public TermoConsentimento termoPendente(String usuarioId) {
        return banco.sql("""
                select t.id, t.version, t.title, t.content, t.content_hash, t.published_at, u.name as published_by
                from consent_terms t inner join users u on u.id = t.published_by_user_id
                where t.version = """ + VIGENTE + " and not " + ACEITE_AUDITADO)
                .param("usuario", usuarioId)
                .query((l, n) -> new TermoConsentimento(l.getString("id"), l.getInt("version"), l.getString("title"), l.getString("content"),
                        l.getString("content_hash"), Tempo.ler(l, "published_at"), l.getString("published_by")))
                .optional()
                .orElse(null);
    }

    private static final String SELECT_VERSAO = """
            select t.id, t.version, t.title, t.content, t.content_hash, t.published_at, u.name as published_by,
                   t.version = """ + VIGENTE + """
             as vigente
            from consent_terms t inner join users u on u.id = t.published_by_user_id
            """;

    @Override
    public List<VersaoTermo> listar() {
        return banco.sql(SELECT_VERSAO + " order by t.version desc").query((l, n) -> versao(l)).list();
    }

    @Override
    public VersaoTermo obter(String termoId) {
        return banco.sql(SELECT_VERSAO + " where t.id = :id::uuid").param("id", termoId).query((l, n) -> versao(l)).optional()
                .orElseThrow(() -> FalhaNegocio.naoEncontrado("Versão do termo não encontrada."));
    }

    private static VersaoTermo versao(java.sql.ResultSet l) throws java.sql.SQLException {
        return new VersaoTermo(l.getString("id"), l.getInt("version"), l.getString("title"), l.getString("content"), l.getString("content_hash"),
                Tempo.ler(l, "published_at"), l.getString("published_by"), l.getBoolean("vigente"));
    }

    @Override
    public VersaoTermo publicar(String titulo, String conteudo, String hashConteudo, Ator ator) {
        return transacao.execute(estado -> {
            // Serializa publicações concorrentes para que o número de versão seja sequencial.
            banco.sql("lock table consent_terms in share row exclusive mode").update();
            String id = banco.sql("""
                    insert into consent_terms (version, title, content, content_hash, published_by_user_id)
                    values ((select coalesce(max(version), 0) + 1 from consent_terms), :titulo, :conteudo, :hash, :autor::uuid)
                    returning id
                    """)
                    .param("titulo", titulo)
                    .param("conteudo", conteudo)
                    .param("hash", hashConteudo)
                    .param("autor", ator.usuarioId())
                    .query(String.class)
                    .single();
            VersaoTermo versao = obter(id);
            auditoria.registrar(ator, "CONSENT_TERM_PUBLISHED", "consent_term", id,
                    Mapas.de("version", versao.versao(), "title", titulo, "contentHash", hashConteudo));
            return versao;
        });
    }

    @Override
    public Aceito aceitar(String termoId, Ator ator, String agente) {
        return transacao.execute(estado -> {
            record Termo(int versao, String hash, boolean vigente) {
            }
            Termo termo = banco.sql("select version, content_hash, version = " + VIGENTE + " as vigente from consent_terms where id = :id::uuid")
                    .param("id", termoId)
                    .query((l, n) -> new Termo(l.getInt("version"), l.getString("content_hash"), l.getBoolean("vigente")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado("Versão do termo não encontrada."));
            if (!termo.vigente()) {
                throw FalhaNegocio.conflito("O termo foi atualizado. Leia a versão vigente antes de concordar.");
            }
            // Serializa aceites simultâneos do mesmo usuário para a mesma versão (evita evento duplicado).
            banco.sql("select 1 from (select pg_advisory_xact_lock(hashtext(:chave))) bloqueio")
                    .param("chave", "consent:" + termoId + ":" + ator.usuarioId())
                    .query(Integer.class).single();
            List<Aceito> existente = banco.sql("""
                    select ae.created_at from audit_events ae
                    where ae.action = 'CONSENT_TERM_ACCEPTED' and ae.resource_type = 'consent_term'
                      and ae.resource_id = :termo::uuid and ae.actor_user_id = :usuario::uuid
                    order by ae.created_at limit 1
                    """)
                    .param("termo", termoId).param("usuario", ator.usuarioId())
                    .query((l, n) -> new Aceito(termo.versao(), Tempo.ler(l, "created_at"))).list();
            if (!existente.isEmpty()) {
                return existente.get(0);
            }
            java.time.Instant agora = Tempo.agora();
            // O evento guarda usuário, setor ativo e data/hora; os metadados, a versão, o hash do texto aceito e o navegador.
            auditoria.registrar(ator, "CONSENT_TERM_ACCEPTED", "consent_term", termoId,
                    Mapas.de("version", termo.versao(), "contentHash", termo.hash(), "userAgent", agente));
            return new Aceito(termo.versao(), agora);
        });
    }
}
