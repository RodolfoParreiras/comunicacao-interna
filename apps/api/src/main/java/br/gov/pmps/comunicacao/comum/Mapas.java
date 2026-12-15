package br.gov.pmps.comunicacao.comum;

import java.util.LinkedHashMap;
import java.util.Map;

/** Mapas ordenados que aceitam null, usados em metadados de auditoria e no hash canônico. */
public final class Mapas {

    private Mapas() {
    }

    public static Map<String, Object> de(Object... chavesValores) {
        if (chavesValores.length % 2 != 0) {
            throw new IllegalArgumentException("Informe pares de chave e valor.");
        }
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (int indice = 0; indice < chavesValores.length; indice += 2) {
            mapa.put((String) chavesValores[indice], chavesValores[indice + 1]);
        }
        return mapa;
    }
}
