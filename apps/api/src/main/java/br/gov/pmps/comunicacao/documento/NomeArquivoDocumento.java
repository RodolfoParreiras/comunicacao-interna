package br.gov.pmps.comunicacao.documento;

import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.gov.pmps.comunicacao.comum.Textos;

/** Nomes seguros de arquivos baixados: sem acentos, espaços ou caracteres especiais. */
public final class NomeArquivoDocumento {

    private NomeArquivoDocumento() {
    }

    /** Ex.: MEMORANDO-2-2026-HML.pdf; rascunhos usam o identificador do documento. */
    public static String pdf(String id, String nomeTipo, String numero, String siglaOrigem) {
        String identificacao = numero != null ? parteSegura(numero) : "RASCUNHO-" + id;
        return Stream.of(parteSegura(nomeTipo), identificacao, parteSegura(siglaOrigem != null ? siglaOrigem : "SETOR"))
                .filter(parte -> !parte.isEmpty())
                .collect(Collectors.joining("-")) + ".pdf";
    }

    /** Versão ASCII do nome original de um anexo, usada no parâmetro filename do Content-Disposition. */
    public static String asciiAnexo(String nomeOriginal) {
        return Textos.semAcentos(nomeOriginal).replaceAll("[^A-Za-z0-9._-]+", "-");
    }

    private static String parteSegura(String valor) {
        return Textos.semAcentos(valor).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", "");
    }
}
