package br.gov.pmps.comunicacao.documento;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import br.gov.pmps.comunicacao.comum.Textos;

/**
 * Sanitização do HTML produzido pelo editor. Mantém apenas etiquetas, atributos, protocolos e estilos de uma
 * lista fechada, descarta scripts e eventos e aceita somente imagens PNG/JPEG incorporadas. A lista de estilos
 * deve permanecer igual à de {@code applyInlineStyles()} na interface web.
 */
public final class ConteudoDocumento {

    // Cores em hexadecimal ou rgb()/rgba(), formato que o navegador grava ao aplicar cor de fundo.
    private static final Pattern COR = Pattern.compile(
            "^(#[0-9a-fA-F]{3,8}|rgba?\\(\\s*\\d{1,3}\\s*,\\s*\\d{1,3}\\s*,\\s*\\d{1,3}\\s*(,\\s*(0|1|0?\\.\\d+)\\s*)?\\))$");
    private static final Pattern IMAGEM_INCORPORADA = Pattern.compile("^data:image/(png|jpeg);base64,[A-Za-z0-9+/=]+$");
    /** Recuo à esquerda em níveis de 2em, até 10 níveis. Também lido por {@link ConversorConteudoPdf}. */
    static final Pattern RECUO = Pattern.compile("^(2|4|6|8|10|12|14|16|18|20)em$");
    private static final Pattern PROTOCOLO = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]*):");

    private static final Set<String> ETIQUETAS = Set.of("p", "div", "br", "strong", "b", "em", "i", "u", "s", "h1", "h2", "h3",
            "ul", "ol", "li", "blockquote", "a", "img", "table", "thead", "tbody", "tr", "th", "td", "hr", "span",
            "sup", "sub", "pre", "code", "details", "summary", "font");
    private static final Set<String> SEM_FECHAMENTO = Set.of("br", "hr", "img");
    // O conteúdo destas etiquetas não é texto exibível e é descartado junto com elas.
    private static final Set<String> CONTEUDO_DESCARTADO = Set.of("script", "style", "textarea", "option", "noscript");
    private static final Map<String, List<String>> ATRIBUTOS = Map.of(
            "a", List.of("href", "target", "rel"),
            "img", List.of("src", "alt"),
            "span", List.of("id", "style"),
            "font", List.of("face", "size", "color", "style"));
    private static final Map<String, Pattern> ESTILOS = Map.ofEntries(
            Map.entry("text-align", Pattern.compile("^(left|right|center|justify)$")),
            Map.entry("font-weight", Pattern.compile("^(normal|bold|[1-9]00)$")),
            Map.entry("font-style", Pattern.compile("^(normal|italic)$")),
            Map.entry("text-decoration", Pattern.compile("^(none|underline|line-through)$")),
            Map.entry("font-family", Pattern.compile("^[a-zA-Z0-9 ,'-]{1,80}$")),
            Map.entry("font-size", Pattern.compile("^(?:[1-9]|[1-9][0-9])(?:px|pt|em|rem|%)$")),
            Map.entry("color", COR),
            Map.entry("background-color", COR),
            Map.entry("line-height", Pattern.compile("^(?:1|2|3)(?:\\.\\d)?$")),
            Map.entry("page-break-after", Pattern.compile("^always$")),
            // Recuo do parágrafo aplicado pelos botões de recuo e pela tecla Tab do editor (em níveis de 2em).
            Map.entry("margin-left", RECUO));

    private ConteudoDocumento() {
    }

    public static String sanitizar(String html) {
        StringBuilder saida = new StringBuilder();
        for (Node no : Jsoup.parseBodyFragment(html).body().childNodes()) {
            escrever(no, saida);
        }
        return Textos.aparar(saida.toString());
    }

    /** O conteúdo precisa ter texto visível ou ao menos uma imagem. */
    public static boolean possuiConteudo(String htmlSanitizado) {
        if (Pattern.compile("<img\\b", Pattern.CASE_INSENSITIVE).matcher(htmlSanitizado).find()) {
            return true;
        }
        String texto = htmlSanitizado.replaceAll("<[^>]*>", "").replaceAll("(?i)&nbsp;", " ");
        return !Textos.aparar(texto).isEmpty();
    }

    private static void escrever(Node no, StringBuilder saida) {
        if (no instanceof TextNode texto) {
            saida.append(escaparTexto(texto.getWholeText()));
            return;
        }
        if (no instanceof DataNode) {
            return;
        }
        if (!(no instanceof Element elemento)) {
            return;
        }
        String etiqueta = elemento.normalName();
        if (etiqueta.equals("strike")) {
            etiqueta = "s";
        }
        if (CONTEUDO_DESCARTADO.contains(etiqueta)) {
            return;
        }
        if (!ETIQUETAS.contains(etiqueta)) {
            // Etiquetas não permitidas são descartadas, preservando o texto interno.
            elemento.childNodes().forEach(filho -> escrever(filho, saida));
            return;
        }
        List<String[]> atributos = atributos(etiqueta, elemento);
        if (etiqueta.equals("img") && atributos.stream().noneMatch(atributo -> atributo[0].equals("src"))) {
            return;
        }
        saida.append('<').append(etiqueta);
        for (String[] atributo : atributos) {
            saida.append(' ').append(atributo[0]).append("=\"").append(escaparAtributo(atributo[1])).append('"');
        }
        if (SEM_FECHAMENTO.contains(etiqueta)) {
            saida.append(" />");
            return;
        }
        saida.append('>');
        elemento.childNodes().forEach(filho -> escrever(filho, saida));
        saida.append("</").append(etiqueta).append('>');
    }

    private static List<String[]> atributos(String etiqueta, Element elemento) {
        List<String> permitidos = ATRIBUTOS.getOrDefault(etiqueta, List.of());
        List<String[]> resultado = new ArrayList<>();
        for (Attribute atributo : elemento.attributes()) {
            String nome = atributo.getKey().toLowerCase(Locale.ROOT);
            String valor = atributo.getValue();
            if (nome.equals("style")) {
                String estilo = filtrarEstilo(valor);
                if (!estilo.isEmpty()) {
                    resultado.add(new String[] { "style", estilo });
                }
            } else if (permitidos.contains(nome)) {
                if (nome.equals("href") && !protocoloPermitido(valor, Set.of("http", "https", "mailto"))) {
                    continue;
                }
                if (nome.equals("src") && (!etiqueta.equals("img") || !IMAGEM_INCORPORADA.matcher(valor).matches())) {
                    continue;
                }
                resultado.add(new String[] { nome, valor });
            }
        }
        if (etiqueta.equals("a")) {
            // Links sempre abrem em nova aba sem acesso à janela de origem.
            resultado.removeIf(atributo -> atributo[0].equals("target") || atributo[0].equals("rel"));
            resultado.add(new String[] { "target", "_blank" });
            resultado.add(new String[] { "rel", "noopener noreferrer" });
        }
        return resultado;
    }

    private static boolean protocoloPermitido(String url, Set<String> protocolos) {
        String limpo = url.replaceAll("[\\x00-\\x20]", "");
        var correspondencia = PROTOCOLO.matcher(limpo);
        return !correspondencia.find() || protocolos.contains(correspondencia.group(1).toLowerCase(Locale.ROOT));
    }

    private static String filtrarEstilo(String estilo) {
        List<String> aceitos = new ArrayList<>();
        for (String declaracao : estilo.split(";")) {
            int separador = declaracao.indexOf(':');
            if (separador < 0) {
                continue;
            }
            String propriedade = Textos.aparar(declaracao.substring(0, separador)).toLowerCase(Locale.ROOT);
            String valor = Textos.aparar(declaracao.substring(separador + 1));
            Pattern regra = ESTILOS.get(propriedade);
            if (regra != null && regra.matcher(valor).matches()) {
                aceitos.add(propriedade + ":" + valor);
            }
        }
        return String.join(";", aceitos);
    }

    private static String escaparTexto(String texto) {
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String escaparAtributo(String texto) {
        return escaparTexto(texto).replace("\"", "&quot;");
    }
}
