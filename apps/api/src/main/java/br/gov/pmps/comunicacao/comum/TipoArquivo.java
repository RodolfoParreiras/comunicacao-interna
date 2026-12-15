package br.gov.pmps.comunicacao.comum;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * Reconhecimento de formatos pela assinatura binária (magic bytes); a extensão ou o tipo declarado nunca bastam
 * para aceitar um arquivo. Hoje o único envio de arquivos aceito pelo sistema é o brasão institucional.
 */
public final class TipoArquivo {

    /** Formato reconhecido: tipo MIME e extensão usada no nome físico do arquivo. */
    public record Detectado(String tipoMime, String extensao) {
    }

    private static final byte[] PNG = { (byte) 137, 80, 78, 71, 13, 10, 26, 10 };

    private TipoArquivo() {
    }

    static boolean comecaCom(byte[] conteudo, byte[] prefixo) {
        return conteudo.length >= prefixo.length && Arrays.equals(Arrays.copyOf(conteudo, prefixo.length), prefixo);
    }

    static boolean jpeg(byte[] conteudo) {
        return conteudo.length >= 3 && (conteudo[0] & 0xff) == 0xff && (conteudo[1] & 0xff) == 0xd8 && (conteudo[2] & 0xff) == 0xff;
    }

    static boolean webp(byte[] conteudo) {
        return conteudo.length >= 12 && new String(conteudo, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(conteudo, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
    }

    /** Brasão institucional: PNG, JPEG ou WebP reconhecidos apenas pelo conteúdo. */
    public static Optional<Detectado> detectarImagemBrasao(byte[] conteudo) {
        if (comecaCom(conteudo, PNG)) {
            return Optional.of(new Detectado("image/png", "png"));
        }
        if (jpeg(conteudo)) {
            return Optional.of(new Detectado("image/jpeg", "jpg"));
        }
        if (webp(conteudo)) {
            return Optional.of(new Detectado("image/webp", "webp"));
        }
        return Optional.empty();
    }
}
