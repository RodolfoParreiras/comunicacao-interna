package br.gov.pmps.comunicacao.organizacao;

/** Normalização e validação dos dígitos verificadores do CPF. */
public final class Cpf {

    private Cpf() {
    }

    public static String normalizar(String valor) {
        return valor.replaceAll("\\D", "");
    }

    public static boolean valido(String valor) {
        String cpf = normalizar(valor);
        if (!cpf.matches("^\\d{11}$") || cpf.matches("^(\\d)\\1{10}$")) {
            return false;
        }
        return digito(cpf, 9) == cpf.charAt(9) - '0' && digito(cpf, 10) == cpf.charAt(10) - '0';
    }

    private static int digito(String cpf, int tamanho) {
        int soma = 0;
        for (int indice = 0; indice < tamanho; indice++) {
            soma += (cpf.charAt(indice) - '0') * (tamanho + 1 - indice);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
