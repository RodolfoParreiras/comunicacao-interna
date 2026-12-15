package br.gov.pmps.comunicacao.autenticacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AutenticacaoDoisFatoresTest {

    @Test
    void geraEValidaTotpCompativelComRfc6238() {
        String segredo = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        assertThat(AutenticacaoDoisFatores.totp(segredo, 59_000)).isEqualTo("287082");
        assertThat(AutenticacaoDoisFatores.verificarTotp(segredo, "287082", 59_000)).isTrue();
        assertThat(AutenticacaoDoisFatores.verificarTotp(segredo, "000000", 59_000)).isFalse();
    }

    @Test
    void protegeOSegredoComCriptografiaAutenticada() {
        String segredo = "JBSWY3DPEHPK3PXP";
        String cifrado = AutenticacaoDoisFatores.cifrarSegredo(segredo, "uma-chave-de-teste-com-mais-de-32-caracteres");
        assertThat(cifrado).doesNotContain(segredo);
        assertThat(AutenticacaoDoisFatores.decifrarSegredo(cifrado, "uma-chave-de-teste-com-mais-de-32-caracteres")).isEqualTo(segredo);
        assertThatThrownBy(() -> AutenticacaoDoisFatores.decifrarSegredo(cifrado, "outra-chave-de-teste-com-mais-de-32-caracteres"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codificaEDecodificaBase32() {
        byte[] dados = "12345678901234567890".getBytes();
        String codificado = AutenticacaoDoisFatores.codificarBase32(dados);
        assertThat(codificado).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(AutenticacaoDoisFatores.decodificarBase32(codificado)).isEqualTo(dados);
    }
}
