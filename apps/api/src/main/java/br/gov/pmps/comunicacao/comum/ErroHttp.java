package br.gov.pmps.comunicacao.comum;

/**
 * Falha esperada de uma operação, devolvida ao cliente com status e mensagem segura.
 * O código opcional permite que a interface reaja a situações específicas (ex.: MFA pendente).
 */
public class ErroHttp extends RuntimeException {

    private final int status;
    private final String codigo;

    public ErroHttp(int status, String mensagem) {
        this(status, mensagem, null);
    }

    public ErroHttp(int status, String mensagem, String codigo) {
        super(mensagem, null, false, false);
        this.status = status;
        this.codigo = codigo;
    }

    public int getStatus() {
        return status;
    }

    public String getCodigo() {
        return codigo;
    }

    public static ErroHttp requisicaoInvalida(String mensagem) {
        return new ErroHttp(400, mensagem);
    }

    public static ErroHttp proibido(String mensagem) {
        return new ErroHttp(403, mensagem);
    }

    public static ErroHttp naoEncontrado(String mensagem) {
        return new ErroHttp(404, mensagem);
    }

    public static ErroHttp conflito(String mensagem) {
        return new ErroHttp(409, mensagem);
    }
}
