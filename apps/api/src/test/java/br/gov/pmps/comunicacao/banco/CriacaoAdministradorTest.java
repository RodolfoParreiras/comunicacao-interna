package br.gov.pmps.comunicacao.banco;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CriacaoAdministradorTest {

    @Test
    void geraSenhaTemporariaForteSemCaracteresAmbiguos() {
        Set<String> geradas = new HashSet<>();
        for (int vez = 0; vez < 200; vez++) {
            String senha = CriacaoAdministrador.gerarSenhaTemporaria();
            assertThat(senha).hasSize(CriacaoAdministrador.TAMANHO_SENHA)
                    .containsPattern("[A-Z]").containsPattern("[a-z]").containsPattern("[0-9]").containsPattern("[@#$%&*+\\-=?]")
                    .doesNotContainPattern("[0O1lI]");
            geradas.add(senha);
        }
        assertThat(geradas).hasSize(200);
    }
}
