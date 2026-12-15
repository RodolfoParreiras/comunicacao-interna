package br.gov.pmps.comunicacao.tipodocumental;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Tipo documental e sua política de numeração. */
public record TipoDocumental(
        @JsonProperty("id") String id,
        @JsonProperty("name") String nome,
        @JsonProperty("code") String codigo,
        @JsonProperty("description") @JsonInclude(JsonInclude.Include.NON_NULL) String descricao,
        @JsonProperty("numberingScope") String escopoNumeracao,
        @JsonProperty("annualReset") boolean reinicioAnual,
        @JsonProperty("templateBody") @JsonInclude(JsonInclude.Include.NON_NULL) String modelo,
        @JsonProperty("active") boolean ativo) {
}
