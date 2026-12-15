package br.gov.pmps.comunicacao.comum;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Validação explícita das entradas da API. Cada regra reproduz o contrato público já usado pela interface:
 * campos opcionais podem ser omitidos, mas não enviados como null, e textos são normalizados antes das checagens.
 */
public final class Validacao {

    public static final Pattern UUID = Pattern.compile(
            "^([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"
                    + "|00000000-0000-0000-0000-000000000000|ffffffff-ffff-ffff-ffff-ffffffffffff)$");
    private static final Pattern EMAIL = Pattern.compile(
            "^(?!\\.)(?!.*\\.\\.)([A-Za-z0-9_'+\\-.]*)[A-Za-z0-9_+-]@([A-Za-z0-9][A-Za-z0-9\\-]*\\.)+[A-Za-z]{2,}$");
    public static final Pattern DATA = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private Validacao() {
    }

    /** Falha de validação sem mensagem própria; o chamador define a mensagem pública. */
    public static final class ErroValidacao extends RuntimeException {
        public ErroValidacao() {
            super(null, null, false, false);
        }
    }

    public static <T> T validar(Supplier<T> leitura, String mensagemErro) {
        try {
            return leitura.get();
        } catch (ErroValidacao | ErroHttp | FalhaNegocio erro) {
            throw ErroHttp.requisicaoInvalida(mensagemErro);
        }
    }

    public static void exigir(boolean condicao) {
        if (!condicao) {
            throw new ErroValidacao();
        }
    }

    public static JsonNode objeto(JsonNode corpo) {
        exigir(corpo != null && corpo.isObject());
        return corpo;
    }

    /**
     * Objeto JSON com lista fechada de campos: qualquer campo não previsto invalida a requisição, o que impede
     * atribuição em massa e torna explícito o contrato de cada recurso.
     */
    public static JsonNode objeto(JsonNode corpo, String... camposPermitidos) {
        JsonNode objeto = objeto(corpo);
        Set<String> permitidos = Set.of(camposPermitidos);
        objeto.fieldNames().forEachRemaining(campo -> exigir(permitidos.contains(campo)));
        return objeto;
    }

    /** Parâmetros de consulta com lista fechada de nomes. */
    public static Map<String, String> parametros(Map<String, String> consulta, String... permitidos) {
        Set<String> nomes = Set.of(permitidos);
        consulta.keySet().forEach(nome -> exigir(nomes.contains(nome)));
        return consulta;
    }

    public static boolean presente(JsonNode objeto, String campo) {
        return objeto.has(campo);
    }

    public static Texto texto(JsonNode objeto, String campo) {
        JsonNode no = objeto.get(campo);
        if (no == null) {
            return new Texto(null);
        }
        exigir(no.isTextual());
        return new Texto(no.textValue());
    }

    /** Texto vindo da query string ou dos parâmetros de rota (null quando ausente). */
    public static Texto texto(String valor) {
        return new Texto(valor);
    }

    public static boolean logico(JsonNode objeto, String campo, Boolean padrao) {
        JsonNode no = objeto.get(campo);
        if (no == null) {
            exigir(padrao != null);
            return padrao;
        }
        exigir(no.isBoolean());
        return no.booleanValue();
    }

    /** Inteiro de um corpo JSON; retorna null quando o campo opcional está ausente. */
    public static Integer inteiro(JsonNode objeto, String campo, int minimo, int maximo, boolean obrigatorio) {
        JsonNode no = objeto.get(campo);
        if (no == null) {
            exigir(!obrigatorio);
            return null;
        }
        exigir(no.isNumber() && (no.isIntegralNumber() || no.doubleValue() == Math.rint(no.doubleValue())));
        double valor = no.doubleValue();
        exigir(valor >= minimo && valor <= maximo);
        return (int) valor;
    }

    /** Inteiro da query string com conversão numérica, como em z.coerce.number().int(). */
    public static int inteiroConsulta(String valor, int minimo, int maximo, int padrao) {
        if (valor == null) {
            return padrao;
        }
        double numero;
        String aparado = Textos.aparar(valor);
        try {
            numero = aparado.isEmpty() ? 0 : Double.parseDouble(aparado);
        } catch (NumberFormatException erro) {
            throw new ErroValidacao();
        }
        exigir(!Double.isNaN(numero) && numero == Math.rint(numero) && numero >= minimo && numero <= maximo);
        return (int) numero;
    }

    public static List<JsonNode> lista(JsonNode objeto, String campo, int minimo, int maximo) {
        JsonNode no = objeto.get(campo);
        exigir(no != null && no.isArray() && no.size() >= minimo && no.size() <= maximo);
        List<JsonNode> itens = new ArrayList<>();
        no.forEach(itens::add);
        return itens;
    }

    public static boolean ehUuid(String valor) {
        return valor != null && UUID.matcher(valor).matches();
    }

    public static String uuid(String valor) {
        exigir(ehUuid(valor));
        return valor;
    }

    /** Fluxo de normalização e checagem de um campo texto. */
    public static final class Texto {
        private String valor;
        private boolean opcional;

        private Texto(String valor) {
            this.valor = valor;
        }

        public Texto opcional() {
            this.opcional = true;
            return this;
        }

        private Texto aplicar(UnaryOperator<String> transformacao) {
            if (valor != null) {
                valor = transformacao.apply(valor);
            }
            return this;
        }

        private Texto checar(Predicate<String> regra) {
            if (valor != null) {
                Validacao.exigir(regra.test(valor));
            }
            return this;
        }

        public Texto aparar() {
            return aplicar(Textos::aparar);
        }

        public Texto minusculo() {
            return aplicar(texto -> texto.toLowerCase(Locale.ROOT));
        }

        public Texto maiusculo() {
            return aplicar(texto -> texto.toUpperCase(Locale.ROOT));
        }

        public Texto transformar(UnaryOperator<String> transformacao) {
            return aplicar(transformacao);
        }

        public Texto tamanho(int minimo, int maximo) {
            return checar(texto -> texto.length() >= minimo && texto.length() <= maximo);
        }

        public Texto minimo(int minimo) {
            return checar(texto -> texto.length() >= minimo);
        }

        public Texto maximo(int maximo) {
            return checar(texto -> texto.length() <= maximo);
        }

        public Texto padrao(Pattern padrao) {
            return checar(texto -> padrao.matcher(texto).matches());
        }

        public Texto email() {
            return padrao(EMAIL);
        }

        public Texto uuid() {
            return padrao(UUID);
        }

        public Texto data() {
            return padrao(DATA);
        }

        public Texto url() {
            return checar(texto -> {
                try {
                    URI uri = new URI(texto);
                    return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())) && uri.getHost() != null;
                } catch (Exception erro) {
                    return false;
                }
            });
        }

        public Texto entre(Set<String> permitidos) {
            return checar(permitidos::contains);
        }

        public Texto exigir(Predicate<String> regra) {
            return checar(regra);
        }

        public Texto padraoSeAusente(String padrao) {
            if (valor == null) {
                valor = padrao;
            }
            return this;
        }

        public String valor() {
            if (valor == null) {
                Validacao.exigir(opcional);
            }
            return valor;
        }
    }
}
