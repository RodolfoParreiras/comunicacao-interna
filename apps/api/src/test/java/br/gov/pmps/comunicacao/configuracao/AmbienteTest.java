package br.gov.pmps.comunicacao.configuracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.gov.pmps.comunicacao.comum.PadraoBusca;

class AmbienteTest {

    private static Map<String, String> producaoSegura() {
        Map<String, String> variaveis = new HashMap<>();
        variaveis.put("NODE_ENV", "production");
        variaveis.put("DATABASE_URL", "postgresql://pmps:SenhaBancoExclusiva-2026@postgres:5432/comunicacao_interna");
        variaveis.put("DOCUMENT_SIGNING_SECRET", "segredo-de-assinatura-aleatorio-com-mais-de-32-caracteres");
        variaveis.put("MFA_ENCRYPTION_SECRET", "segredo-de-mfa-aleatorio-com-mais-de-32-caracteres-x");
        return variaveis;
    }

    private static Map<String, String> producaoCom(String chave, String valor) {
        Map<String, String> variaveis = producaoSegura();
        if (valor == null) {
            variaveis.remove(chave);
        } else {
            variaveis.put(chave, valor);
        }
        return variaveis;
    }

    @Test
    void recusaEmProducaoOsSegredosPadraoPublicadosNoCodigo() {
        assertThatThrownBy(() -> Ambiente.carregar(producaoCom("DOCUMENT_SIGNING_SECRET", null))).hasMessageContaining("DOCUMENT_SIGNING_SECRET");
        assertThatThrownBy(() -> Ambiente.carregar(producaoCom("MFA_ENCRYPTION_SECRET", null))).hasMessageContaining("MFA_ENCRYPTION_SECRET");
        assertThatThrownBy(() -> Ambiente.carregar(producaoCom("DOCUMENT_SIGNING_SECRET", "troque-por-um-segredo-aleatorio-com-no-minimo-32-caracteres")))
                .hasMessageContaining("DOCUMENT_SIGNING_SECRET");
    }

    @Test
    void recusaEmProducaoASenhaPadraoOuCurtaDoBanco() {
        assertThatThrownBy(() -> Ambiente.carregar(producaoCom("DATABASE_URL", "postgresql://pmps:pmps@postgres:5432/comunicacao_interna")))
                .hasMessageContaining("DATABASE_URL");
        assertThatThrownBy(() -> Ambiente.carregar(producaoCom("DATABASE_URL", "postgresql://pmps:curta@postgres:5432/comunicacao_interna")))
                .hasMessageContaining("DATABASE_URL");
    }

    @Test
    void aceitaProducaoComSegredosExclusivosEMantemOsPadroesForaDeProducao() {
        assertThat(Ambiente.carregar(producaoSegura()).nodeEnv()).isEqualTo("production");
        assertThat(Ambiente.carregar(Map.of("NODE_ENV", "development")).documentSigningSecret()).startsWith("development-only-");
    }

    @Test
    void recusaValoresForaDoIntervaloPermitido() {
        assertThatThrownBy(() -> Ambiente.carregar(Map.of("GLOBAL_RATE_LIMIT_MAX", "5"))).hasMessageContaining("GLOBAL_RATE_LIMIT_MAX");
        assertThatThrownBy(() -> Ambiente.carregar(Map.of("COOKIE_SECURE", "sim"))).hasMessageContaining("COOKIE_SECURE");
    }

    @Test
    void converteDatabaseUrlParaConexaoJdbc() {
        UrlBanco banco = UrlBanco.de("postgresql://pmps:Senha%40Forte@postgres:5433/comunicacao_interna");
        assertThat(banco.jdbcUrl()).isEqualTo("jdbc:postgresql://postgres:5433/comunicacao_interna");
        assertThat(banco.usuario()).isEqualTo("pmps");
        assertThat(banco.senha()).isEqualTo("Senha@Forte");
    }

    @Test
    void trataCuringasDoLikeComoTextoLiteral() {
        assertThat(PadraoBusca.contem("50%_a\\b")).isEqualTo("%50\\%\\_a\\\\b%");
        assertThat(PadraoBusca.contem("memorando")).isEqualTo("%memorando%");
    }
}
