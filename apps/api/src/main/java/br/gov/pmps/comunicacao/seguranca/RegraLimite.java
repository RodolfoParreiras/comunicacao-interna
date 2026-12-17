package br.gov.pmps.comunicacao.seguranca;

import java.time.Duration;

/** Regra de limitação: no máximo {@code maximo} requisições por chave dentro da janela. */
public record RegraLimite(String nome, int maximo, Duration janela) {

    public static final RegraLimite LOGIN = new RegraLimite("login", 5, Duration.ofMinutes(1));
    public static final RegraLimite TROCA_SENHA = new RegraLimite("troca-senha", 5, Duration.ofMinutes(5));
    public static final RegraLimite CADASTRO_MFA = new RegraLimite("cadastro-mfa", 5, Duration.ofHours(1));
    public static final RegraLimite CONFIRMACAO_MFA = new RegraLimite("confirmacao-mfa", 5, Duration.ofMinutes(5));
    public static final RegraLimite BRASAO = new RegraLimite("brasao", 5, Duration.ofMinutes(10));
    public static final RegraLimite VALIDACAO_PUBLICA = new RegraLimite("validacao-publica", 30, Duration.ofMinutes(1));
    public static final RegraLimite QR_VALIDACAO = new RegraLimite("qr-validacao", 30, Duration.ofMinutes(1));
    public static final RegraLimite ASSINATURA = new RegraLimite("assinatura", 5, Duration.ofMinutes(5));
    public static final RegraLimite CANCELAMENTO = new RegraLimite("cancelamento", 5, Duration.ofMinutes(5));

    public static RegraLimite global(int maximo) {
        return new RegraLimite("global", maximo, Duration.ofMinutes(1));
    }
}
