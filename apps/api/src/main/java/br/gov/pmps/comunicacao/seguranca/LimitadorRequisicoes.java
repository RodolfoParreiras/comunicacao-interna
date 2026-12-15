package br.gov.pmps.comunicacao.seguranca;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import br.gov.pmps.comunicacao.comum.ErroLimiteRequisicoes;

/**
 * Contador em memória com janela fixa por regra e chave (IP ou conta). Cada instância da aplicação
 * mantém seu próprio estado; o proxy aplica limites adicionais de conexão e rajada.
 */
public class LimitadorRequisicoes {

    private static final int LIMPEZA_A_PARTIR_DE = 10_000;

    private final Map<String, Janela> janelas = new ConcurrentHashMap<>();
    private final Clock relogio;

    public LimitadorRequisicoes() {
        this(Clock.systemUTC());
    }

    public LimitadorRequisicoes(Clock relogio) {
        this.relogio = relogio;
    }

    private record Janela(long inicio, int contagem) {
    }

    /** Registra a tentativa e lança {@link ErroLimiteRequisicoes} quando o máximo da janela foi superado. */
    public void registrar(RegraLimite regra, String chave) {
        long agora = relogio.millis();
        long duracao = regra.janela().toMillis();
        if (janelas.size() > LIMPEZA_A_PARTIR_DE) {
            janelas.values().removeIf(janela -> agora - janela.inicio() >= duracao);
        }
        Janela atual = janelas.compute(regra.nome() + "|" + chave, (identificador, janela) ->
                janela == null || agora - janela.inicio() >= duracao ? new Janela(agora, 1) : new Janela(janela.inicio(), janela.contagem() + 1));
        if (atual.contagem() > regra.maximo()) {
            long restante = Math.max(1, (atual.inicio() + duracao - agora + 999) / 1000);
            throw new ErroLimiteRequisicoes(restante);
        }
    }
}
