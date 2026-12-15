package br.gov.pmps.comunicacao.comum;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Datas com precisão de milissegundos, como já gravadas pelo sistema. A precisão é relevante porque
 * os instantes participam do hash e da prova HMAC das assinaturas.
 */
public final class Tempo {

    public static final ZoneId FUSO_INSTITUCIONAL = ZoneId.of("America/Sao_Paulo");
    private static final Locale PORTUGUES = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm:ss").withZone(FUSO_INSTITUCIONAL);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(FUSO_INSTITUCIONAL);
    private static final DateTimeFormatter DATA_EXTENSO = DateTimeFormatter.ofPattern("dd 'de' MMMM 'de' yyyy", PORTUGUES).withZone(FUSO_INSTITUCIONAL);

    private Tempo() {
    }

    public static Instant agora() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    /** Formato ISO 8601 em UTC com milissegundos (equivalente a Date.prototype.toISOString). */
    public static String iso(Instant instante) {
        return ISO.format(instante);
    }

    public static Instant lerIso(String valor) {
        return Instant.parse(valor).truncatedTo(ChronoUnit.MILLIS);
    }

    /** Início do dia informado (AAAA-MM-DD) no horário de Brasília. */
    public static Instant inicioDoDia(String data) {
        return OffsetDateTime.parse(data + "T00:00:00.000-03:00").toInstant();
    }

    /** Fim do dia informado (AAAA-MM-DD) no horário de Brasília. */
    public static Instant fimDoDia(String data) {
        return OffsetDateTime.parse(data + "T23:59:59.999-03:00").toInstant();
    }

    public static String dataHora(Instant instante) {
        return DATA_HORA.format(instante);
    }

    public static String data(Instant instante) {
        return DATA.format(instante);
    }

    public static String dataPorExtenso(Instant instante) {
        return DATA_EXTENSO.format(instante);
    }

    public static OffsetDateTime sql(Instant instante) {
        return instante == null ? null : instante.atOffset(ZoneOffset.UTC);
    }

    public static Instant ler(ResultSet linha, String coluna) throws SQLException {
        OffsetDateTime valor = linha.getObject(coluna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant().truncatedTo(ChronoUnit.MILLIS);
    }
}
