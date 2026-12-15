package br.gov.pmps.comunicacao.documento;

public class DocumentoEstadoArquivado extends DocumentoEstado {

    private DocumentoEstadoArquivado() {
    }

    private static final DocumentoEstadoArquivado INSTANCE = new DocumentoEstadoArquivado();

    public static DocumentoEstadoArquivado getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "ARCHIVED";
    }

    @Override
    public String getDescricao() {
        return "Arquivado";
    }
}
