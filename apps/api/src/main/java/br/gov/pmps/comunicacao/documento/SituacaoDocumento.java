package br.gov.pmps.comunicacao.documento;

import java.time.Instant;

/** Situação do documento do ponto de vista do usuário e do setor ativo, exibida nas listagens. */
public final class SituacaoDocumento {

    /** Indicadores calculados para o usuário e o setor ativo. */
    public record Indicadores(String status, Instant prazo, boolean destinatario, boolean visualizado, boolean ciente, boolean assinado,
            boolean solicitacoesPendentes, boolean solicitadoAoSetor) {
    }

    private SituacaoDocumento() {
    }

    public static String calcular(Indicadores indicadores, Instant agora) {
        DocumentoEstado estado = DocumentoEstado.doCodigo(indicadores.status());
        if (estado.cancelado()) {
            return "CANCELLED";
        }
        if (estado.permiteEdicao()) {
            if (indicadores.solicitadoAoSetor()) {
                return "SIGNATURE_REQUESTED";
            }
            if (indicadores.solicitacoesPendentes()) {
                return "AWAITING_SIGNATURES";
            }
            return indicadores.assinado() ? "SIGNED" : "DRAFT";
        }
        if (!indicadores.destinatario()) {
            return "SENT";
        }
        if (!indicadores.ciente() && indicadores.prazo() != null && indicadores.prazo().isBefore(agora)) {
            return "OVERDUE";
        }
        if (!indicadores.visualizado()) {
            return "UNREAD";
        }
        return indicadores.ciente() ? "ACKNOWLEDGED" : "ACKNOWLEDGEMENT_PENDING";
    }

    /** Visualizações só são contabilizadas em documentos recebidos, fora do setor de origem. */
    public static boolean registraVisualizacao(String status, String setorOrigemId, String setorLeitorId) {
        return DocumentoEstado.doCodigo(status).recebidoPelosDestinatarios() && !setorOrigemId.equals(setorLeitorId);
    }
}
