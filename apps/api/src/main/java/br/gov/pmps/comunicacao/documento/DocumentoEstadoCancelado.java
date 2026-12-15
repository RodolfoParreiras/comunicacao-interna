package br.gov.pmps.comunicacao.documento;

public class DocumentoEstadoCancelado extends DocumentoEstado {

    private DocumentoEstadoCancelado() {
    }

    private static final DocumentoEstadoCancelado INSTANCE = new DocumentoEstadoCancelado();

    public static DocumentoEstadoCancelado getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "CANCELLED";
    }

    @Override
    public String getDescricao() {
        return "Cancelado";
    }
}
