package br.gov.pmps.comunicacao.comum;

import java.util.LinkedHashMap;
import java.util.Map;

/** Limite de requisições excedido; o corpo da resposta mantém o formato já consumido pela interface. */
public class ErroLimiteRequisicoes extends RuntimeException {

    public static final String MENSAGEM = "Muitas tentativas. Aguarde antes de tentar novamente.";

    private final long segundosParaNovaTentativa;

    public ErroLimiteRequisicoes(long segundosParaNovaTentativa) {
        super(MENSAGEM, null, false, false);
        this.segundosParaNovaTentativa = segundosParaNovaTentativa;
    }

    public long getSegundosParaNovaTentativa() {
        return segundosParaNovaTentativa;
    }

    public static Map<String, Object> corpo() {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("statusCode", 429);
        corpo.put("error", MENSAGEM);
        corpo.put("message", "Limite de requisições excedido.");
        return corpo;
    }
}
