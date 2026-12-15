package br.gov.pmps.comunicacao.configuracao;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Converte DATABASE_URL (postgresql://usuario:senha@host:porta/banco) para os dados de conexão JDBC. */
public record UrlBanco(String jdbcUrl, String usuario, String senha) {

    public static UrlBanco de(String databaseUrl) {
        URI uri = URI.create(databaseUrl);
        String usuario = "";
        String senha = "";
        String credenciais = uri.getRawUserInfo();
        if (credenciais != null) {
            int separador = credenciais.indexOf(':');
            usuario = decodificar(separador < 0 ? credenciais : credenciais.substring(0, separador));
            senha = separador < 0 ? "" : decodificar(credenciais.substring(separador + 1));
        }
        int porta = uri.getPort() < 0 ? 5432 : uri.getPort();
        String consulta = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        return new UrlBanco("jdbc:postgresql://" + uri.getHost() + ":" + porta + uri.getRawPath() + consulta, usuario, senha);
    }

    private static String decodificar(String valor) {
        return URLDecoder.decode(valor.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
