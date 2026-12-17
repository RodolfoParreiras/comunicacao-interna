package br.gov.pmps.comunicacao.autorizacao;

import java.util.List;

/** Regras de composição das permissões efetivas: concessões diretas do vínculo restringidas pelo modo do setor. */
public final class ResolucaoPermissoes {

    /** Permissões retiradas de qualquer usuário enquanto o setor estiver em modo apenas leitura. */
    public static final List<String> BLOQUEADAS_EM_SETOR_APENAS_LEITURA = List.of(
            "document.create", "document.send", "document.respond", "document.sign", "document.cancel");

    private ResolucaoPermissoes() {
    }

    public static List<String> aplicarModoSetor(List<String> concedidas, boolean apenasLeitura) {
        return apenasLeitura ? concedidas.stream().filter(codigo -> !BLOQUEADAS_EM_SETOR_APENAS_LEITURA.contains(codigo)).toList() : concedidas;
    }
}
