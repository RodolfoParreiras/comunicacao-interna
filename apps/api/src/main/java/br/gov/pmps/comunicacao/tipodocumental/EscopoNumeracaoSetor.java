package br.gov.pmps.comunicacao.tipodocumental;

/** Numeração própria de cada setor. */
public class EscopoNumeracaoSetor extends EscopoNumeracao {

    private EscopoNumeracaoSetor() {
    }

    private static final EscopoNumeracaoSetor INSTANCE = new EscopoNumeracaoSetor();

    public static EscopoNumeracaoSetor getInstance() {
        return INSTANCE;
    }

    @Override
    public String getCodigo() {
        return "UNIT";
    }

    @Override
    public String chave(String setorId, String secretariaId) {
        return setorId;
    }
}
