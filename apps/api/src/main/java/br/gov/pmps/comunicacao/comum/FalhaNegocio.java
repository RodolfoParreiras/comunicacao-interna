package br.gov.pmps.comunicacao.comum;

/**
 * Falha prevista de uma regra de negócio, sem dependência do protocolo HTTP. Serviços e repositórios lançam esta
 * exceção; somente a camada web ({@link TratadorErros}) decide o status devolvido ao cliente.
 */
public class FalhaNegocio extends RuntimeException {

    /** Natureza da falha, traduzida para o status HTTP correspondente pela camada web. */
    public enum Tipo {
        DADOS_INVALIDOS, NAO_AUTENTICADO, ACESSO_NEGADO, NAO_ENCONTRADO, CONFLITO, FORMATO_NAO_SUPORTADO
    }

    private final Tipo tipo;
    private final String codigo;

    public FalhaNegocio(Tipo tipo, String mensagem) {
        this(tipo, mensagem, null);
    }

    /** @param codigo código público opcional devolvido junto da mensagem para o cliente tratar o caso */
    public FalhaNegocio(Tipo tipo, String mensagem, String codigo) {
        super(mensagem, null, false, false);
        this.tipo = tipo;
        this.codigo = codigo;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public String getCodigo() {
        return codigo;
    }

    public static FalhaNegocio dadosInvalidos(String mensagem) {
        return new FalhaNegocio(Tipo.DADOS_INVALIDOS, mensagem);
    }

    public static FalhaNegocio naoAutenticado(String mensagem) {
        return new FalhaNegocio(Tipo.NAO_AUTENTICADO, mensagem);
    }

    /** Senha de confirmação incorreta numa operação sensível: a sessão continua válida. */
    public static FalhaNegocio reautenticacaoRecusada(String mensagem) {
        return new FalhaNegocio(Tipo.NAO_AUTENTICADO, mensagem, "REAUTHENTICATION_FAILED");
    }

    public static FalhaNegocio acessoNegado(String mensagem) {
        return new FalhaNegocio(Tipo.ACESSO_NEGADO, mensagem);
    }

    public static FalhaNegocio naoEncontrado(String mensagem) {
        return new FalhaNegocio(Tipo.NAO_ENCONTRADO, mensagem);
    }

    public static FalhaNegocio conflito(String mensagem) {
        return new FalhaNegocio(Tipo.CONFLITO, mensagem);
    }

    public static FalhaNegocio formatoNaoSuportado(String mensagem) {
        return new FalhaNegocio(Tipo.FORMATO_NAO_SUPORTADO, mensagem);
    }
}
