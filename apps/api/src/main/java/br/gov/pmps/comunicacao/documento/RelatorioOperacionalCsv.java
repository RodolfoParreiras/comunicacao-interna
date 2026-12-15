package br.gov.pmps.comunicacao.documento;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import br.gov.pmps.comunicacao.comum.ExportadorCsv;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.MovimentoTipo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PendenciaCiencia;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RelatorioOperacional;

/** Exportação do relatório operacional do setor em CSV. */
public class RelatorioOperacionalCsv extends ExportadorCsv {

    private final RelatorioOperacional relatorio;

    public RelatorioOperacionalCsv(RelatorioOperacional relatorio) {
        this.relatorio = relatorio;
    }

    @Override
    protected List<List<Object>> linhas() {
        List<List<Object>> linhas = new ArrayList<>();
        linhas.add(List.of("RELATÓRIO OPERACIONAL DO SETOR"));
        linhas.add(List.of("Período", Tempo.data(relatorio.periodo().inicio()) + " a " + Tempo.data(relatorio.periodo().fim())));
        linhas.add(List.of());
        linhas.add(List.of("Indicador", "Valor"));
        linhas.add(List.of("Documentos recebidos", relatorio.totais().recebidos()));
        linhas.add(List.of("Documentos enviados", relatorio.totais().enviados()));
        linhas.add(List.of("Ciências registradas", relatorio.totais().cientes()));
        linhas.add(List.of("Ciências pendentes", relatorio.totais().cienciasPendentes()));
        linhas.add(List.of("Prazos vencidos", relatorio.totais().vencidos()));
        linhas.add(Arrays.asList("Tempo médio de ciência (horas)", relatorio.totais().mediaHorasCiencia()));
        linhas.add(List.of());
        linhas.add(List.of("MOVIMENTAÇÃO POR TIPO DOCUMENTAL"));
        linhas.add(List.of("Tipo documental", "Recebidos", "Enviados", "Total"));
        for (MovimentoTipo tipo : relatorio.porTipo()) {
            linhas.add(List.of(tipo.nomeTipo(), tipo.recebidos(), tipo.enviados(), tipo.recebidos() + tipo.enviados()));
        }
        linhas.add(List.of());
        linhas.add(List.of("PENDÊNCIAS DE CIÊNCIA"));
        linhas.add(List.of("Documento", "Assunto", "Tipo", "Origem", "Envio", "Prazo", "Situação"));
        for (PendenciaCiencia item : relatorio.pendencias()) {
            linhas.add(Arrays.asList(item.numero(), item.assunto(), item.nomeTipo(), item.nomeSetorOrigem(),
                    item.enviadoEm() != null ? Tempo.data(item.enviadoEm()) : "", item.prazo() != null ? Tempo.data(item.prazo()) : "",
                    item.vencido() ? "Vencido" : "Pendente"));
        }
        return linhas;
    }
}
