package br.gov.pmps.comunicacao.tipodocumental;

import java.util.Map;

/**
 * Strategy do escopo da numeração oficial: define a chave da sequência em que o próximo número é reservado.
 * Cada estratégia é um Singleton sem estado.
 */
public abstract class EscopoNumeracao {

    public abstract String getCodigo();

    /** Chave da sequência para um documento emitido pelo setor informado. */
    public abstract String chave(String setorId, String secretariaId);

    private static final Map<String, EscopoNumeracao> ESCOPOS = Map.of(
            "GLOBAL", EscopoNumeracaoGlobal.getInstance(),
            "SECRETARIAT", EscopoNumeracaoSecretaria.getInstance(),
            "UNIT", EscopoNumeracaoSetor.getInstance());

    public static EscopoNumeracao doCodigo(String codigo) {
        EscopoNumeracao escopo = ESCOPOS.get(codigo);
        if (escopo == null) {
            throw new IllegalArgumentException("Escopo de numeração desconhecido.");
        }
        return escopo;
    }

    /** Número formatado: com reinício anual, "sequência/ano"; sem reinício, apenas a sequência. */
    public static String formatar(int sequencia, boolean reinicioAnual, int ano) {
        return reinicioAnual ? sequencia + "/" + ano : String.valueOf(sequencia);
    }
}
