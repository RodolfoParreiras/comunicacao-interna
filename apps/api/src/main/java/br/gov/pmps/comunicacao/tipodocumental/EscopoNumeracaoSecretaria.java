package br.gov.pmps.comunicacao.tipodocumental;

/** Numeração compartilhada pelos setores de uma mesma secretaria. */
public class EscopoNumeracaoSecretaria extends EscopoNumeracao {

    private EscopoNumeracaoSecretaria() {
    }

    private static final EscopoNumeracaoSecretaria INSTANCE = new EscopoNumeracaoSecretaria();

    public static EscopoNumeracaoSecretaria getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "SECRETARIAT";
    }

    @Override
    public String chave(String setorId, String secretariaId) {
        return secretariaId;
    }
}
