package br.gov.pmps.comunicacao.autorizacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SetorApenasLeituraTest {

    private static final List<String> TODAS = List.of("audit.read", "document.cancel", "document.create", "document.read",
            "document.respond", "document.send", "document.sign", "reports.unit", "users.manage");

    @Test
    void retiraAsPermissoesDeCriarEnviarResponderEAssinar() {
        List<String> efetivas = ResolucaoPermissoes.aplicarModoSetor(TODAS, true);
        assertThat(efetivas).containsExactly("audit.read", "document.read", "reports.unit", "users.manage");
        assertThat(efetivas).doesNotContainAnyElementsOf(ResolucaoPermissoes.BLOQUEADAS_EM_SETOR_APENAS_LEITURA);
    }

    @Test
    void mantemAsPermissoesQuandoOSetorEstaAtivoNormalmente() {
        assertThat(ResolucaoPermissoes.aplicarModoSetor(TODAS, false)).isEqualTo(TODAS);
    }
}
