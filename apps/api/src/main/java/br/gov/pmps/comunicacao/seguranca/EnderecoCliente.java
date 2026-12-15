package br.gov.pmps.comunicacao.seguranca;

import br.gov.pmps.comunicacao.comum.Textos;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Endereço do cliente usado no controle de abuso. Com TRUST_PROXY, usa o primeiro endereço de
 * X-Forwarded-For, que o proxy da aplicação sobrescreve para impedir falsificação.
 */
public final class EnderecoCliente {

    private EnderecoCliente() {
    }

    public static String de(HttpServletRequest requisicao, boolean confiarNoProxy) {
        if (confiarNoProxy) {
            String encaminhado = requisicao.getHeader("X-Forwarded-For");
            if (encaminhado != null && !encaminhado.isBlank()) {
                return Textos.aparar(encaminhado.split(",")[0]);
            }
        }
        return requisicao.getRemoteAddr();
    }
}
