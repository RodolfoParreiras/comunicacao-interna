package br.gov.pmps.comunicacao.documento;

/**
 * State do ciclo de vida do documento. Cada estado informa quais operações admite; as subclasses são
 * Singletons sem estado próprio, como no padrão State com estados compartilhados.
 */
public abstract class DocumentoEstado {

    public abstract String getCodigo();

    public abstract String getDescricao();

    /** O conteúdo, os destinatários e os anexos ainda podem ser alterados pelo elaborador. */
    public boolean permiteEdicao() {
        return false;
    }

    /** Assinaturas só são registradas antes do envio, sobre a última versão do rascunho. */
    public boolean permiteAssinatura() {
        return false;
    }

    public boolean permiteEnvio() {
        return false;
    }

    /** Apenas documentos enviados e numerados geram o PDF oficial. */
    public boolean permiteImpressao() {
        return false;
    }

    /** Visualizações e ciências só têm valor depois que o documento chega aos destinatários. */
    public boolean recebidoPelosDestinatarios() {
        return false;
    }

    /** Documento enviado que foi cancelado pelo setor de origem: deixa de circular, mas nunca é apagado. */
    public boolean cancelado() {
        return false;
    }

    /** Somente documentos enviados (em circulação) podem ser cancelados. */
    public boolean permiteCancelamento() {
        return recebidoPelosDestinatarios();
    }

    /** Transição do envio; estados que não admitem envio permanecem como estão. */
    public DocumentoEstado enviar() {
        return this;
    }

    public static DocumentoEstado doCodigo(String codigo) {
        return switch (codigo) {
            case "DRAFT" -> DocumentoEstadoRascunho.getInstance();
            case "SENT" -> DocumentoEstadoEnviado.getInstance();
            case "CANCELLED" -> DocumentoEstadoCancelado.getInstance();
            case "ARCHIVED" -> DocumentoEstadoArquivado.getInstance();
            default -> throw new IllegalArgumentException("Situação de documento desconhecida.");
        };
    }
}
