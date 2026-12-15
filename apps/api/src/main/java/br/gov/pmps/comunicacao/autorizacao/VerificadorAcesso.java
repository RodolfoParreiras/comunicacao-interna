package br.gov.pmps.comunicacao.autorizacao;

/**
 * Chain of Responsibility do controle de acesso: cada elo verifica uma condição e, se ela não for atendida,
 * interrompe a cadeia com a resposta adequada; caso contrário, passa o contexto ao próximo elo.
 */
public abstract class VerificadorAcesso {

    private VerificadorAcesso proximo;

    /** Define o próximo elo e o devolve, permitindo montar a cadeia em sequência. */
    public VerificadorAcesso encadear(VerificadorAcesso proximo) {
        this.proximo = proximo;
        return proximo;
    }

    public final void verificar(ContextoAcesso contexto) {
        avaliar(contexto);
        if (proximo != null) {
            proximo.verificar(contexto);
        }
    }

    protected abstract void avaliar(ContextoAcesso contexto);
}
