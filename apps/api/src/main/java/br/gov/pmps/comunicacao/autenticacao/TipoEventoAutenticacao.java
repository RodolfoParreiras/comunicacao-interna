package br.gov.pmps.comunicacao.autenticacao;

/** Eventos registrados na trilha de autenticação (código conforme o tipo enumerado do banco). */
public enum TipoEventoAutenticacao {
    CONTA_ATIVADA("ACCOUNT_ACTIVATED"),
    LOGIN_SUCESSO("LOGIN_SUCCESS"),
    LOGIN_FALHA("LOGIN_FAILURE"),
    SAIDA("LOGOUT"),
    SESSAO_REVOGADA("SESSION_REVOKED"),
    SENHA_ALTERADA("PASSWORD_CHANGED"),
    MFA_ATIVADO("MFA_ENABLED"),
    ACESSO_NEGADO("ACCESS_DENIED");

    private final String codigo;

    TipoEventoAutenticacao(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }
}
