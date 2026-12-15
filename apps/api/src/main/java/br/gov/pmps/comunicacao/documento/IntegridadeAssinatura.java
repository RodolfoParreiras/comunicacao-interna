package br.gov.pmps.comunicacao.documento;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import br.gov.pmps.comunicacao.comum.JsonCanonico;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;

/**
 * Hash de integridade e prova HMAC das assinaturas. O formato é idêntico ao das assinaturas já gravadas:
 * qualquer alteração na ordem dos campos ou no escape invalidaria documentos existentes.
 */
public final class IntegridadeAssinatura {

    /** Elementos vinculados pela assinatura: conteúdo, tipo, assunto, prazo, origem, destinatários e anexos. */
    public record ConteudoAssinado(String documentoId, String versaoId, String tipoDocumentalId, String assunto, String conteudo,
            Instant prazo, boolean enviarTodos, List<String> chavesDestinatarios, List<String> chavesAnexos, String nivelAcesso,
            String setorOrigemId) {
    }

    private IntegridadeAssinatura() {
    }

    public static String hashConteudo(ConteudoAssinado dados) {
        List<String> destinatarios = new ArrayList<>(dados.chavesDestinatarios());
        destinatarios.sort(null);
        List<String> anexos = new ArrayList<>(dados.chavesAnexos());
        anexos.sort(null);
        return sha256(JsonCanonico.serializar(Mapas.de(
                "documentId", dados.documentoId(),
                "versionId", dados.versaoId(),
                "documentTypeId", dados.tipoDocumentalId(),
                "subject", dados.assunto(),
                "content", dados.conteudo(),
                "deadline", dados.prazo() == null ? null : Tempo.iso(dados.prazo()),
                "sendToAllUnits", dados.enviarTodos(),
                "recipientKeys", destinatarios,
                "attachmentKeys", anexos,
                "accessLevel", dados.nivelAcesso(),
                "originUnitId", dados.setorOrigemId())));
    }

    /** Hash do formato anterior, aceito na validação de assinaturas de documentos numerados antigos. */
    public static String hashLegado(String documentoId, String versaoId, String assunto, String conteudo, String numero, String nivelAcesso,
            String setorOrigemId) {
        return sha256(JsonCanonico.serializar(Mapas.de("documentId", documentoId, "versionId", versaoId, "subject", assunto,
                "content", conteudo, "documentNumber", numero, "accessLevel", nivelAcesso, "originUnitId", setorOrigemId)));
    }

    public static String prova(String segredo, String hashConteudo, String assinanteId, Instant assinadoEm, String codigoValidacao) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String mensagem = hashConteudo + ":" + assinanteId + ":" + Tempo.iso(assinadoEm) + ":" + codigoValidacao;
            return HexFormat.of().formatHex(hmac.doFinal(mensagem.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException erro) {
            throw new IllegalStateException(erro);
        }
    }

    public static boolean provaConfere(String armazenada, String esperada) {
        return MessageDigest.isEqual(armazenada.getBytes(StandardCharsets.UTF_8), esperada.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException erro) {
            throw new IllegalStateException(erro);
        }
    }
}
