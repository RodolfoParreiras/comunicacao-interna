package br.gov.pmps.comunicacao.tipodocumental;

/** Numeração única para toda a instituição. */
public class EscopoNumeracaoGlobal extends EscopoNumeracao {

    private EscopoNumeracaoGlobal() {
    }

    private static final EscopoNumeracaoGlobal INSTANCE = new EscopoNumeracaoGlobal();

    public static EscopoNumeracaoGlobal getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "GLOBAL";
    }

    @Override
    public String chave(String setorId, String secretariaId) {
        return "GLOBAL";
    }
}
