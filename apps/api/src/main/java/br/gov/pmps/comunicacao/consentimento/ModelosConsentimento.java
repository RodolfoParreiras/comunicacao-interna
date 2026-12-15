package br.gov.pmps.comunicacao.consentimento;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Registros do termo de consentimento para uso do sistema. */
public final class ModelosConsentimento {

    private ModelosConsentimento() {
    }

    /** Versão publicada do termo; a de maior número é a vigente. */
    public record TermoConsentimento(
            @JsonProperty("id") String id,
            @JsonProperty("version") int versao,
            @JsonProperty("title") String titulo,
            @JsonProperty("content") String conteudo,
            @JsonProperty("contentHash") String hashConteudo,
            @JsonProperty("publishedAt") Instant publicadoEm,
            @JsonProperty("publishedByName") String publicadoPor) {
    }

    /** Versão na listagem administrativa. Os aceites ficam apenas na trilha de auditoria (CONSENT_TERM_ACCEPTED). */
    public record VersaoTermo(
            @JsonProperty("id") String id,
            @JsonProperty("version") int versao,
            @JsonProperty("title") String titulo,
            @JsonProperty("content") String conteudo,
            @JsonProperty("contentHash") String hashConteudo,
            @JsonProperty("publishedAt") Instant publicadoEm,
            @JsonProperty("publishedByName") String publicadoPor,
            @JsonProperty("current") boolean vigente) {
    }

    public record ListaTermos(@JsonProperty("items") List<VersaoTermo> itens) {
    }

    public record Aceito(@JsonProperty("version") int versao, @JsonProperty("acceptedAt") Instant aceitoEm) {
    }
}
