package br.gov.pmps.comunicacao.comum;

import java.util.Collection;
import java.util.Map;

/**
 * Serialização idêntica à de JSON.stringify para mapas ordenados, listas, textos, lógicos e null.
 * É usada no hash de integridade das assinaturas: qualquer diferença de escape ou de ordem invalidaria
 * documentos já assinados.
 */
public final class JsonCanonico {

    private JsonCanonico() {
    }

    public static String serializar(Object valor) {
        StringBuilder saida = new StringBuilder();
        escrever(saida, valor);
        return saida.toString();
    }

    private static void escrever(StringBuilder saida, Object valor) {
        if (valor == null) {
            saida.append("null");
        } else if (valor instanceof String texto) {
            escreverTexto(saida, texto);
        } else if (valor instanceof Boolean logico) {
            saida.append(logico ? "true" : "false");
        } else if (valor instanceof Integer || valor instanceof Long) {
            saida.append(valor);
        } else if (valor instanceof Map<?, ?> mapa) {
            saida.append('{');
            boolean primeiro = true;
            for (Map.Entry<?, ?> item : mapa.entrySet()) {
                if (!primeiro) {
                    saida.append(',');
                }
                primeiro = false;
                escreverTexto(saida, String.valueOf(item.getKey()));
                saida.append(':');
                escrever(saida, item.getValue());
            }
            saida.append('}');
        } else if (valor instanceof Collection<?> lista) {
            saida.append('[');
            boolean primeiro = true;
            for (Object item : lista) {
                if (!primeiro) {
                    saida.append(',');
                }
                primeiro = false;
                escrever(saida, item);
            }
            saida.append(']');
        } else {
            throw new IllegalArgumentException("Tipo não suportado na serialização canônica: " + valor.getClass().getSimpleName());
        }
    }

    private static void escreverTexto(StringBuilder saida, String texto) {
        saida.append('"');
        for (int indice = 0; indice < texto.length(); indice++) {
            char c = texto.charAt(indice);
            switch (c) {
                case '"' -> saida.append("\\\"");
                case '\\' -> saida.append("\\\\");
                case '\b' -> saida.append("\\b");
                case '\f' -> saida.append("\\f");
                case '\n' -> saida.append("\\n");
                case '\r' -> saida.append("\\r");
                case '\t' -> saida.append("\\t");
                default -> {
                    if (c < 0x20 || surrogateIsolado(texto, indice)) {
                        saida.append(String.format("\\u%04x", (int) c));
                    } else {
                        saida.append(c);
                    }
                }
            }
        }
        saida.append('"');
    }

    private static boolean surrogateIsolado(String texto, int indice) {
        char c = texto.charAt(indice);
        if (Character.isHighSurrogate(c)) {
            return indice + 1 >= texto.length() || !Character.isLowSurrogate(texto.charAt(indice + 1));
        }
        if (Character.isLowSurrogate(c)) {
            return indice == 0 || !Character.isHighSurrogate(texto.charAt(indice - 1));
        }
        return false;
    }
}
