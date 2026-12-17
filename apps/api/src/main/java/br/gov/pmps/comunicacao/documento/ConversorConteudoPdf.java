package br.gov.pmps.comunicacao.documento;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import br.gov.pmps.comunicacao.comum.Textos;

/** Converte o HTML sanitizado do documento em blocos de texto e imagem para o PDF oficial. */
public final class ConversorConteudoPdf {

    public record Trecho(String texto, boolean negrito, boolean italico, boolean sublinhado) {
    }

    public record Bloco(List<Trecho> trechos, String alinhamento, float tamanho, float antes, float depois, float recuo, byte[] imagem) {
    }

    private static final Set<String> BLOCOS = Set.of("p", "div", "h1", "h2", "h3", "blockquote", "li");
    private static final Pattern ALINHAMENTO = Pattern.compile("text-align:\\s*(left|center|right|justify)", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGRITO = Pattern.compile("font-weight:\\s*(bold|[6-9]00)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ITALICO = Pattern.compile("font-style:\\s*italic", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUBLINHADO = Pattern.compile("text-decoration:\\s*underline", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECUO = Pattern.compile("margin-left:\\s*(\\d{1,2})em", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGEM = Pattern.compile("^data:image/(?:png|jpeg);base64,([A-Za-z0-9+/=]+)$");

    private ConversorConteudoPdf() {
    }

    public static List<Bloco> blocos(String html) {
        List<Bloco> blocos = new ArrayList<>();
        Element corpo = Jsoup.parseBodyFragment(html).body();
        corpo.childNodes().forEach(no -> percorrer(no, "", blocos));
        if (blocos.isEmpty()) {
            blocos.add(new Bloco(List.of(new Trecho("Documento sem conteúdo.", false, false, false)), "left", 10.5f, 0, 7, 0, null));
        }
        return blocos;
    }

    private static void percorrer(Node no, String prefixoLista, List<Bloco> blocos) {
        if (no instanceof TextNode texto) {
            if (!Textos.aparar(texto.getWholeText()).isEmpty()) {
                for (String linha : texto.getWholeText().split("\\r?\\n")) {
                    String aparada = Textos.aparar(linha);
                    if (!aparada.isEmpty()) {
                        blocos.add(new Bloco(List.of(new Trecho(aparada, false, false, false)), "left", 10.5f, 0, 7, 0, null));
                    }
                }
            }
            return;
        }
        if (!(no instanceof Element elemento)) {
            return;
        }
        String etiqueta = elemento.normalName();
        if (BLOCOS.contains(etiqueta)) {
            List<Trecho> trechos = new ArrayList<>(trechos(elemento, false, false, false));
            if (!prefixoLista.isEmpty() && !trechos.isEmpty()) {
                Trecho primeiro = trechos.get(0);
                trechos.set(0, new Trecho(prefixoLista + primeiro.texto(), primeiro.negrito(), primeiro.italico(), primeiro.sublinhado()));
            }
            if (trechos.stream().anyMatch(trecho -> !Textos.aparar(trecho.texto()).isEmpty())) {
                float tamanho = switch (etiqueta) {
                    case "h1" -> 16f;
                    case "h2" -> 14f;
                    case "h3" -> 12f;
                    default -> 10.5f;
                };
                float recuo = (etiqueta.equals("blockquote") ? 18 : !prefixoLista.isEmpty() ? 12 : 0) + recuo(elemento, tamanho);
                blocos.add(new Bloco(trechos, alinhamento(elemento), tamanho, etiqueta.startsWith("h") ? 8 : 0, 7, recuo, null));
            }
            return;
        }
        if (etiqueta.equals("ul") || etiqueta.equals("ol")) {
            int indice = 0;
            for (Element item : elemento.children()) {
                if (item.normalName().equals("li")) {
                    indice++;
                    percorrer(item, etiqueta.equals("ol") ? indice + ". " : "• ", blocos);
                }
            }
            return;
        }
        if (etiqueta.equals("table")) {
            for (Element linha : elemento.select("tr")) {
                List<String> celulas = new ArrayList<>();
                boolean cabecalho = false;
                for (Element celula : linha.children()) {
                    if (celula.normalName().equals("td") || celula.normalName().equals("th")) {
                        cabecalho |= celula.normalName().equals("th");
                        celulas.add(Textos.aparar(String.join("", trechos(celula, false, false, false).stream().map(Trecho::texto).toList())));
                    }
                }
                if (!celulas.isEmpty()) {
                    blocos.add(new Bloco(List.of(new Trecho(String.join("   |   ", celulas), cabecalho, false, false)), "left", 9.5f, 0, 4, 0, null));
                }
            }
            return;
        }
        if (etiqueta.equals("img")) {
            Matcher imagem = IMAGEM.matcher(elemento.attr("src"));
            if (imagem.matches()) {
                blocos.add(new Bloco(List.of(), "center", 10, 0, 8, 0, Base64.getDecoder().decode(imagem.group(1))));
            }
            return;
        }
        elemento.childNodes().forEach(filho -> percorrer(filho, "", blocos));
    }

    private static List<Trecho> trechos(Node no, boolean negrito, boolean italico, boolean sublinhado) {
        if (no instanceof TextNode texto) {
            String conteudo = texto.getWholeText();
            return conteudo.isEmpty() ? List.of() : List.of(new Trecho(conteudo.replaceAll("\\s+", " "), negrito, italico, sublinhado));
        }
        if (!(no instanceof Element elemento)) {
            return List.of();
        }
        String etiqueta = elemento.normalName();
        if (etiqueta.equals("br")) {
            return List.of(new Trecho("\n", negrito, italico, sublinhado));
        }
        String estilo = elemento.attr("style");
        boolean emNegrito = negrito || Set.of("strong", "b", "th").contains(etiqueta) || NEGRITO.matcher(estilo).find();
        boolean emItalico = italico || Set.of("em", "i").contains(etiqueta) || ITALICO.matcher(estilo).find();
        boolean emSublinhado = sublinhado || etiqueta.equals("u") || SUBLINHADO.matcher(estilo).find();
        List<Trecho> resultado = new ArrayList<>();
        elemento.childNodes().forEach(filho -> resultado.addAll(trechos(filho, emNegrito, emItalico, emSublinhado)));
        return resultado;
    }

    /** Recuo do parágrafo (margin-left em "em"), convertido em pontos pelo tamanho da fonte do bloco. */
    private static float recuo(Element elemento, float tamanho) {
        Matcher recuo = RECUO.matcher(elemento.attr("style"));
        return recuo.find() && ConteudoDocumento.RECUO.matcher(recuo.group(1) + "em").matches()
                ? Integer.parseInt(recuo.group(1)) * tamanho
                : 0;
    }

    private static String alinhamento(Element elemento) {
        Matcher alinhamento = ALINHAMENTO.matcher(elemento.attr("style"));
        return alinhamento.find() ? alinhamento.group(1).toLowerCase(Locale.ROOT) : "left";
    }
}
