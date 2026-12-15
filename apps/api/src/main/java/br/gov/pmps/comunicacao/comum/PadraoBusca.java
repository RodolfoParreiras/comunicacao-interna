package br.gov.pmps.comunicacao.comum;

/**
 * Monta o padrão de busca "contém" para LIKE/ILIKE tratando a entrada do usuário como texto literal:
 * os curingas % e _ e a barra invertida (caractere de escape padrão do PostgreSQL) são escapados.
 */
public final class PadraoBusca {

    private PadraoBusca() {
    }

    public static String contem(String valor) {
        StringBuilder padrao = new StringBuilder("%");
        for (char c : valor.toCharArray()) {
            if (c == '\\' || c == '%' || c == '_') {
                padrao.append('\\');
            }
            padrao.append(c);
        }
        return padrao.append('%').toString();
    }
}
