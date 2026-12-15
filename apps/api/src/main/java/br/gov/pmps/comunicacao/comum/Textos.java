package br.gov.pmps.comunicacao.comum;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Operações de texto com a mesma semântica usada pela interface web (JavaScript). */
public final class Textos {

    private static final Pattern MARCAS_DIACRITICAS = Pattern.compile("\\p{M}+");
    private static final String NAO_ESCAPADOS_URI = "-_.!~*'()";

    private Textos() {
    }

    /** Equivalente a String.prototype.trim: inclui espaço não separável e demais espaços Unicode. */
    public static String aparar(String valor) {
        int inicio = 0;
        int fim = valor.length();
        while (inicio < fim && espaco(valor.charAt(inicio))) {
            inicio++;
        }
        while (fim > inicio && espaco(valor.charAt(fim - 1))) {
            fim--;
        }
        return valor.substring(inicio, fim);
    }

    public static boolean vazio(String valor) {
        return valor == null || aparar(valor).isEmpty();
    }

    private static boolean espaco(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\f' || c == '\r'
                || c == ' ' || c == ' ' || (c >= ' ' && c <= ' ')
                || c == ' ' || c == ' ' || c == ' ' || c == ' ' || c == '　' || c == '﻿';
    }

    /** Remove acentos (decomposição NFD seguida da retirada das marcas diacríticas). */
    public static String semAcentos(String valor) {
        return MARCAS_DIACRITICAS.matcher(Normalizer.normalize(valor, Normalizer.Form.NFD)).replaceAll("");
    }

    /** Equivalente a encodeURIComponent. */
    public static String codificarComponenteUri(String valor) {
        StringBuilder resultado = new StringBuilder();
        for (byte b : valor.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || NAO_ESCAPADOS_URI.indexOf(c) >= 0) {
                resultado.append((char) c);
            } else {
                resultado.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16))).append(Character.toUpperCase(Character.forDigit(c & 0xf, 16)));
            }
        }
        return resultado.toString();
    }

    /** Equivalente a decodeURIComponent: sequências inválidas resultam em exceção, e "+" não vira espaço. */
    public static String decodificarComponenteUri(String valor) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        StringBuilder resultado = new StringBuilder();
        int indice = 0;
        while (indice < valor.length()) {
            char c = valor.charAt(indice);
            if (c != '%') {
                descarregar(bytes, resultado);
                resultado.append(c);
                indice++;
                continue;
            }
            if (indice + 2 >= valor.length()) {
                throw new IllegalArgumentException("Sequência de escape incompleta.");
            }
            int alto = Character.digit(valor.charAt(indice + 1), 16);
            int baixo = Character.digit(valor.charAt(indice + 2), 16);
            if (alto < 0 || baixo < 0) {
                throw new IllegalArgumentException("Sequência de escape inválida.");
            }
            bytes.write((alto << 4) | baixo);
            indice += 3;
        }
        descarregar(bytes, resultado);
        return resultado.toString();
    }

    private static void descarregar(ByteArrayOutputStream bytes, StringBuilder destino) {
        if (bytes.size() == 0) {
            return;
        }
        try {
            destino.append(StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes.toByteArray())));
        } catch (CharacterCodingException erro) {
            throw new IllegalArgumentException("Sequência UTF-8 inválida.", erro);
        }
        bytes.reset();
    }
}
