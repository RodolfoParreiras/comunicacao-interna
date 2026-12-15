package br.gov.pmps.comunicacao.organizacao;

/** Normalização e validação dos dígitos verificadores do CNPJ. */
public final class Cnpj {

    private static final int[] PESOS_PRIMEIRO = { 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2 };
    private static final int[] PESOS_SEGUNDO = { 6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2 };

    private Cnpj() {
    }

    public static String normalizar(String valor) {
        return valor.replaceAll("\\D", "");
    }

    public static boolean valido(String valor) {
        String cnpj = normalizar(valor);
        if (!cnpj.matches("^\\d{14}$") || cnpj.matches("^(\\d)\\1{13}$")) {
            return false;
        }
        return calcular(cnpj, PESOS_PRIMEIRO) == cnpj.charAt(12) - '0' && calcular(cnpj, PESOS_SEGUNDO) == cnpj.charAt(13) - '0';
    }

    private static int calcular(String cnpj, int[] pesos) {
        int soma = 0;
        for (int indice = 0; indice < pesos.length; indice++) {
            soma += (cnpj.charAt(indice) - '0') * pesos[indice];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
