package br.gov.pmps.comunicacao.autenticacao;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonValue;

/** Situação da conta de acesso. */
public enum SituacaoConta {
    PENDENTE("PENDING"),
    ATIVA("ACTIVE"),
    BLOQUEADA("BLOCKED"),
    INATIVA("INACTIVE");

    private final String codigo;

    SituacaoConta(String codigo) {
        this.codigo = codigo;
    }

    @JsonValue
    public String codigo() {
        return codigo;
    }

    public static SituacaoConta doCodigo(String codigo) {
        return Arrays.stream(values()).filter(situacao -> situacao.codigo.equals(codigo)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Situação de conta desconhecida."));
    }
}
