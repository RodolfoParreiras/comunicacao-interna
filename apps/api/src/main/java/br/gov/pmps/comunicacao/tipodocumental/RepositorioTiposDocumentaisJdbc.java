package br.gov.pmps.comunicacao.tipodocumental;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GravadorAuditoria;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;

public class RepositorioTiposDocumentaisJdbc implements RepositorioTiposDocumentais {

    private final JdbcClient banco;
    private final TransactionTemplate transacao;
    private final GravadorAuditoria auditoria;

    public RepositorioTiposDocumentaisJdbc(JdbcClient banco, TransactionTemplate transacao) {
        this.banco = banco;
        this.transacao = transacao;
        this.auditoria = new GravadorAuditoria(banco);
    }

    @Override
    public List<TipoDocumental> listar() {
        return banco.sql("""
                select id, name, code, description, numbering_scope::text as numbering_scope, annual_reset, template_body, active
                from document_types order by name
                """)
                .query((l, n) -> new TipoDocumental(l.getString("id"), l.getString("name"), l.getString("code"), l.getString("description"),
                        l.getString("numbering_scope"), l.getBoolean("annual_reset"), l.getString("template_body"), l.getBoolean("active")))
                .list();
    }

    @Override
    public Map<String, String> criar(TipoDocumental dados, Ator ator) {
        return transacao.execute(estado -> {
            String id = banco.sql("""
                    insert into document_types (name, code, description, numbering_scope, annual_reset, template_body, active)
                    values (:nome, :codigo, :descricao, :escopo::numbering_scope, :anual, :modelo, :ativo) returning id
                    """)
                    .param("nome", dados.nome())
                    .param("codigo", dados.codigo())
                    .param("descricao", dados.descricao())
                    .param("escopo", dados.escopoNumeracao())
                    .param("anual", dados.reinicioAnual())
                    .param("modelo", dados.modelo())
                    .param("ativo", dados.ativo())
                    .query(String.class)
                    .single();
            auditoria.registrar(ator, "DOCUMENT_TYPE_CREATED", "document_type", id,
                    Mapas.de("code", dados.codigo(), "numberingScope", dados.escopoNumeracao(), "annualReset", dados.reinicioAnual()));
            return Map.of("id", id);
        });
    }

    @Override
    public void atualizar(String id, TipoDocumental dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            int atualizados = banco.sql("""
                    update document_types set name = :nome, code = :codigo, description = :descricao, numbering_scope = :escopo::numbering_scope,
                        annual_reset = :anual, template_body = :modelo, active = :ativo, updated_at = :agora
                    where id = :id::uuid
                    """)
                    .param("nome", dados.nome())
                    .param("codigo", dados.codigo())
                    .param("descricao", dados.descricao())
                    .param("escopo", dados.escopoNumeracao())
                    .param("anual", dados.reinicioAnual())
                    .param("modelo", dados.modelo())
                    .param("ativo", dados.ativo())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", id)
                    .update();
            if (atualizados == 0) {
                throw FalhaNegocio.naoEncontrado("Tipo documental não encontrado.");
            }
            auditoria.registrar(ator, "DOCUMENT_TYPE_UPDATED", "document_type", id, Mapas.de("code", dados.codigo(), "active", dados.ativo(),
                    "numberingScope", dados.escopoNumeracao(), "annualReset", dados.reinicioAnual()));
        });
    }
}
