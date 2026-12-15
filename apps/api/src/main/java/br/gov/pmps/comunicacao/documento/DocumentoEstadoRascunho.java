package br.gov.pmps.comunicacao.documento;

public class DocumentoEstadoRascunho extends DocumentoEstado {

    private DocumentoEstadoRascunho() {
    }

    private static final DocumentoEstadoRascunho INSTANCE = new DocumentoEstadoRascunho();

    public static DocumentoEstadoRascunho getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "DRAFT";
    }

    @Override
    public String getDescricao() {
        return "Rascunho";
    }

    @Override
    public boolean permiteEdicao() {
        return true;
    }

    @Override
    public boolean permiteAssinatura() {
        return true;
    }

    @Override
    public boolean permiteEnvio() {
        return true;
    }

    @Override
    public DocumentoEstado enviar() {
        return DocumentoEstadoEnviado.getInstance();
    }
}
