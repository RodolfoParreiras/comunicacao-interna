package br.gov.pmps.comunicacao.autenticacao;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonValue;

/** Tipo da conta; o código é o valor gravado no banco e trocado com a interface. */
public enum TipoUsuario {
    USUARIO("USER"),
    ADMINISTRADOR("ADMIN");

    private final String codigo;

    TipoUsuario(String codigo) {
        this.codigo = codigo;
    }

    @JsonValue
    public String codigo() {
        return codigo;
    }

    public static TipoUsuario doCodigo(String codigo) {
        return Arrays.stream(values()).filter(tipo -> tipo.codigo.equals(codigo)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Tipo de usuário desconhecido."));
    }
}
