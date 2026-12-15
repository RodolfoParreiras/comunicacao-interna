package br.gov.pmps.comunicacao.comum;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Template Method das exportações CSV: cada relatório informa apenas suas linhas, e o formato comum
 * (BOM, separador ";", aspas e proteção contra injeção de fórmulas em planilhas) fica centralizado aqui.
 */
public abstract class ExportadorCsv {

    private static final Pattern INICIO_FORMULA = Pattern.compile("^[=+\\-@].*", Pattern.DOTALL);

    protected abstract List<List<Object>> linhas();

    public final String gerar() {
        String conteudo = linhas().stream()
                .map(linha -> linha.stream().map(ExportadorCsv::celula).collect(Collectors.joining(";")))
                .collect(Collectors.joining("\r\n"));
        return "﻿" + conteudo + "\r\n";
    }

    static String celula(Object valor) {
        String texto = valor == null ? "" : formatar(valor);
        if (INICIO_FORMULA.matcher(texto).matches()) {
            texto = "'" + texto;
        }
        return "\"" + texto.replace("\"", "\"\"") + "\"";
    }

    private static String formatar(Object valor) {
        if (valor instanceof Double numero) {
            if (numero == Math.rint(numero) && Math.abs(numero) < 1e15) {
                return String.valueOf(numero.longValue());
            }
            return new BigDecimal(Double.toString(numero)).stripTrailingZeros().toPlainString();
        }
        return String.valueOf(valor);
    }
}
