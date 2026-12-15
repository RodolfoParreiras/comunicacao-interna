package br.gov.pmps.comunicacao.saude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;

class SaudeTest {

    @Test
    void informaQueAApiEstaDisponivel() throws Exception {
        MockHttpServletResponse resposta = AplicacaoTeste.padrao().montar().perform(get("/api/v1/health")).andReturn().getResponse();
        JsonNode corpo = AplicacaoTeste.json(resposta);

        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(corpo.get("status").asText()).isEqualTo("ok");
        assertThat(corpo.get("service").asText()).isEqualTo("comunicacao-interna-api");
    }

    @Test
    void respondeRotaInexistenteComoRecursoNaoEncontrado() throws Exception {
        MockHttpServletResponse resposta = AplicacaoTeste.padrao().montar().perform(get("/api/v1/nao-existe")).andReturn().getResponse();
        assertThat(resposta.getStatus()).isEqualTo(404);
    }
}
