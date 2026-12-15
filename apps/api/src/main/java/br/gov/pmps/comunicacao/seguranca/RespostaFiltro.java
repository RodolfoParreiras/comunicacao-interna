package br.gov.pmps.comunicacao.seguranca;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import br.gov.pmps.comunicacao.comum.Json;
import jakarta.servlet.http.HttpServletResponse;

/** Escrita de respostas JSON diretamente pelos filtros, antes de chegar aos controladores. */
final class RespostaFiltro {

    private RespostaFiltro() {
    }

    static void json(HttpServletResponse resposta, int status, Object corpo) throws IOException {
        resposta.setStatus(status);
        resposta.setContentType("application/json; charset=utf-8");
        resposta.getOutputStream().write(Json.escrever(corpo).getBytes(StandardCharsets.UTF_8));
    }
}
