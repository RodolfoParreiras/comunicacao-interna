package br.gov.pmps.comunicacao.suporte;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Repositório falso para testes: cada método recebe uma resposta própria; os demais respondem com valores
 * neutros ou falham como "indisponível no teste", conforme o modo escolhido.
 */
public final class Falso<T> {

    private final Class<T> tipo;
    private final boolean neutro;
    private final Map<String, Function<Object[], Object>> respostas = new HashMap<>();

    private Falso(Class<T> tipo, boolean neutro) {
        this.tipo = tipo;
        this.neutro = neutro;
    }

    /** Métodos não configurados falham, como os repositórios indisponíveis nos testes. */
    public static <T> Falso<T> de(Class<T> tipo) {
        return new Falso<>(tipo, false);
    }

    /** Métodos não configurados devolvem null, false, zero ou lista vazia. */
    public static <T> Falso<T> neutro(Class<T> tipo) {
        return new Falso<>(tipo, true);
    }

    public Falso<T> quando(String metodo, Function<Object[], Object> resposta) {
        respostas.put(metodo, resposta);
        return this;
    }

    public T criar() {
        InvocationHandler tratador = (proxy, metodo, argumentos) -> {
            if (metodo.getDeclaringClass() == Object.class) {
                try {
                    return metodo.invoke(this, argumentos);
                } catch (InvocationTargetException erro) {
                    throw erro.getCause();
                }
            }
            Function<Object[], Object> resposta = respostas.get(metodo.getName());
            if (resposta != null) {
                return resposta.apply(argumentos == null ? new Object[0] : argumentos);
            }
            if (!neutro) {
                throw new UnsupportedOperationException("Repositório indisponível no teste.");
            }
            Class<?> retorno = metodo.getReturnType();
            if (retorno == boolean.class) {
                return false;
            }
            if (retorno == int.class) {
                return 0;
            }
            if (retorno == long.class) {
                return 0L;
            }
            if (retorno == List.class) {
                return List.of();
            }
            return null;
        };
        return tipo.cast(Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, tratador));
    }
}
