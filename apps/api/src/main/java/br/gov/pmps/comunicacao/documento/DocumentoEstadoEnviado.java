package br.gov.pmps.comunicacao.documento;

public class DocumentoEstadoEnviado extends DocumentoEstado {

    private DocumentoEstadoEnviado() {
    }

    private static final DocumentoEstadoEnviado INSTANCE = new DocumentoEstadoEnviado();

    public static DocumentoEstadoEnviado getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "SENT";
    }

    @Override
    public String getDescricao() {
        return "Enviado";
    }

    @Override
    public boolean permiteImpressao() {
        return true;
    }

    @Override
    public boolean recebidoPelosDestinatarios() {
        return true;
    }
}
