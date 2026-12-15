package br.gov.pmps.comunicacao.comum;

import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Grava eventos de auditoria administrativa; chamado dentro da transação da operação auditada. */
public class GravadorAuditoria {

    private final JdbcClient banco;

    public GravadorAuditoria(JdbcClient banco) {
        this.banco = banco;
    }

    public void registrar(Ator ator, String acao, String tipoRecurso, String recursoId, Map<String, Object> metadados) {
        banco.sql("""
                insert into audit_events (actor_user_id, actor_unit_id, action, resource_type, resource_id, metadata)
                values (:usuario::uuid, :setor::uuid, :acao, :tipo, :recurso::uuid, :metadados::jsonb)
                """)
                .param("usuario", ator.usuarioId())
                .param("setor", ator.setorId())
                .param("acao", acao)
                .param("tipo", tipoRecurso)
                .param("recurso", recursoId)
                .param("metadados", metadados == null ? null : Json.escrever(metadados))
                .update();
    }
}
