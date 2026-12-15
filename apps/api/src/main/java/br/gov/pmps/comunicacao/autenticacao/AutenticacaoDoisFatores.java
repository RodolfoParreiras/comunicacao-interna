package br.gov.pmps.comunicacao.autenticacao;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import br.gov.pmps.comunicacao.comum.Textos;

/**
 * TOTP (RFC 6238, SHA-1, 6 dígitos, 30 segundos) e proteção do segredo com AES-256-GCM.
 * O formato cifrado ({@code iv.tag.conteudo} em base64url) é o mesmo já armazenado no banco.
 */
public final class AutenticacaoDoisFatores {

    private static final String ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final Base64.Encoder BASE64URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64URL_LEITOR = Base64.getUrlDecoder();

    private AutenticacaoDoisFatores() {
    }

    public static String codificarBase32(byte[] dados) {
        StringBuilder bits = new StringBuilder();
        for (byte b : dados) {
            bits.append(String.format("%8s", Integer.toBinaryString(b & 0xff)).replace(' ', '0'));
        }
        StringBuilder resultado = new StringBuilder();
        for (int indice = 0; indice < bits.length(); indice += 5) {
            String grupo = bits.substring(indice, Math.min(indice + 5, bits.length()));
            resultado.append(ALFABETO.charAt(Integer.parseInt(String.format("%-5s", grupo).replace(' ', '0'), 2)));
        }
        return resultado.toString();
    }

    public static byte[] decodificarBase32(String valor) {
        String limpo = valor.toUpperCase(Locale.ROOT).replaceAll("[^A-Z2-7]", "");
        StringBuilder bits = new StringBuilder();
        for (char c : limpo.toCharArray()) {
            bits.append(String.format("%5s", Integer.toBinaryString(ALFABETO.indexOf(c))).replace(' ', '0'));
        }
        byte[] bytes = new byte[bits.length() / 8];
        for (int indice = 0; indice < bytes.length; indice++) {
            bytes[indice] = (byte) Integer.parseInt(bits.substring(indice * 8, indice * 8 + 8), 2);
        }
        return bytes;
    }

    public static String gerarSegredo() {
        byte[] bytes = new byte[20];
        ALEATORIO.nextBytes(bytes);
        return codificarBase32(bytes);
    }

    public static String totp(String segredo, long instanteMillis) {
        try {
            long contador = Math.floorDiv(instanteMillis, 30_000L);
            Mac hmac = Mac.getInstance("HmacSHA1");
            hmac.init(new SecretKeySpec(decodificarBase32(segredo), "HmacSHA1"));
            byte[] resumo = hmac.doFinal(ByteBuffer.allocate(8).putLong(contador).array());
            int deslocamento = resumo[resumo.length - 1] & 0x0f;
            int numero = (ByteBuffer.wrap(resumo, deslocamento, 4).getInt() & 0x7fffffff) % 1_000_000;
            return String.format("%06d", numero);
        } catch (GeneralSecurityException erro) {
            throw new IllegalStateException("Não foi possível calcular o código temporário.", erro);
        }
    }

    public static boolean verificarTotp(String segredo, String codigo, long instanteMillis) {
        String normalizado = codigo.replaceAll("\\s", "");
        if (!normalizado.matches("^\\d{6}$")) {
            return false;
        }
        for (long deslocamento : new long[] { -30_000L, 0L, 30_000L }) {
            byte[] esperado = totp(segredo, instanteMillis + deslocamento).getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(esperado, normalizado.getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }

    private static SecretKeySpec chave(String segredoCriptografia) throws GeneralSecurityException {
        byte[] chave = MessageDigest.getInstance("SHA-256").digest(segredoCriptografia.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(chave, "AES");
    }

    public static String cifrarSegredo(String segredo, String segredoCriptografia) {
        try {
            byte[] iv = new byte[12];
            ALEATORIO.nextBytes(iv);
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.ENCRYPT_MODE, chave(segredoCriptografia), new GCMParameterSpec(128, iv));
            byte[] saida = cifra.doFinal(segredo.getBytes(StandardCharsets.UTF_8));
            byte[] conteudo = Arrays.copyOfRange(saida, 0, saida.length - 16);
            byte[] etiqueta = Arrays.copyOfRange(saida, saida.length - 16, saida.length);
            return BASE64URL.encodeToString(iv) + "." + BASE64URL.encodeToString(etiqueta) + "." + BASE64URL.encodeToString(conteudo);
        } catch (GeneralSecurityException erro) {
            throw new IllegalStateException("Não foi possível proteger o segredo MFA.", erro);
        }
    }

    public static String decifrarSegredo(String valor, String segredoCriptografia) {
        String[] partes = valor.split("\\.", -1);
        if (partes.length != 3 || partes[0].isEmpty() || partes[1].isEmpty() || partes[2].isEmpty()) {
            throw new IllegalArgumentException("Segredo MFA armazenado em formato inválido.");
        }
        try {
            byte[] iv = BASE64URL_LEITOR.decode(partes[0]);
            byte[] etiqueta = BASE64URL_LEITOR.decode(partes[1]);
            byte[] conteudo = BASE64URL_LEITOR.decode(partes[2]);
            byte[] entrada = new byte[conteudo.length + etiqueta.length];
            System.arraycopy(conteudo, 0, entrada, 0, conteudo.length);
            System.arraycopy(etiqueta, 0, entrada, conteudo.length, etiqueta.length);
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.DECRYPT_MODE, chave(segredoCriptografia), new GCMParameterSpec(etiqueta.length * 8, iv));
            return new String(cifra.doFinal(entrada), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException erro) {
            throw new IllegalArgumentException("Não foi possível decifrar o segredo MFA.", erro);
        }
    }

    public static String uri(String segredo, String login, String emissor) {
        String emissorCodificado = Textos.codificarComponenteUri(emissor);
        return "otpauth://totp/" + emissorCodificado + ":" + Textos.codificarComponenteUri(login) + "?secret=" + segredo
                + "&issuer=" + emissorCodificado + "&algorithm=SHA1&digits=6&period=30";
    }
}
