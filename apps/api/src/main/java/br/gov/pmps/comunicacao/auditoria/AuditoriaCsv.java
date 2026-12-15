package br.gov.pmps.comunicacao.auditoria;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.EventoAuditoria;
import br.gov.pmps.comunicacao.comum.ExportadorCsv;
import br.gov.pmps.comunicacao.comum.Tempo;

/** Exportação da auditoria em CSV. */
public class AuditoriaCsv extends ExportadorCsv {

    private static final Map<String, String> SEVERIDADES = Map.of("INFO", "Informativo", "ATTENTION", "Atenção", "CRITICAL", "Crítico");

    private final List<EventoAuditoria> eventos;

    public AuditoriaCsv(List<EventoAuditoria> eventos) {
        this.eventos = eventos;
    }

    @Override
    protected List<List<Object>> linhas() {
        List<List<Object>> linhas = new ArrayList<>();
        linhas.add(List.of("Data e hora", "Severidade", "Fonte", "Usuário", "Login", "Ação", "Recurso", "Identificador"));
        for (EventoAuditoria evento : eventos) {
            linhas.add(java.util.Arrays.asList(Tempo.dataHora(evento.criadoEm()), SEVERIDADES.get(evento.severidade()),
                    "authentication".equals(evento.fonte()) ? "Autenticação" : "Administrativa", evento.nomeUsuario(), evento.loginUsuario(),
                    evento.acao(), evento.tipoRecurso(), evento.recursoId()));
        }
        return linhas;
    }
}
