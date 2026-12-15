package br.gov.pmps.comunicacao.seguranca;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

/** Cabeçalhos HTTP de segurança aplicados a todas as respostas da API, inclusive erros. */
public class FiltroCabecalhosSeguranca extends OncePerRequestFilter {

    private static final String POLITICA_CONTEUDO = "default-src 'self';base-uri 'self';font-src 'self' https: data:;"
            + "form-action 'self';frame-ancestors 'self';img-src 'self' data:;object-src 'none';script-src 'self';"
            + "script-src-attr 'none';style-src 'self' https: 'unsafe-inline';upgrade-insecure-requests";

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        resposta.setHeader("Content-Security-Policy", POLITICA_CONTEUDO);
        resposta.setHeader("Cross-Origin-Opener-Policy", "same-origin");
        resposta.setHeader("Cross-Origin-Resource-Policy", "same-origin");
        resposta.setHeader("Origin-Agent-Cluster", "?1");
        resposta.setHeader("Referrer-Policy", "no-referrer");
        resposta.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        resposta.setHeader("X-Content-Type-Options", "nosniff");
        resposta.setHeader("X-DNS-Prefetch-Control", "off");
        resposta.setHeader("X-Download-Options", "noopen");
        resposta.setHeader("X-Frame-Options", "SAMEORIGIN");
        resposta.setHeader("X-Permitted-Cross-Domain-Policies", "none");
        resposta.setHeader("X-XSS-Protection", "0");
        // Respostas da API contêm dados de sessão e de documentos: por padrão não são guardadas em cache.
        // Um controlador pode substituir a política (ex.: brasão público), sem duplicar o cabeçalho.
        RespostaCacheControlada controlada = new RespostaCacheControlada(resposta);
        controlada.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        cadeia.doFilter(requisicao, controlada);
    }

    /** Garante um único Cache-Control: o valor definido por último prevalece. */
    static final class RespostaCacheControlada extends HttpServletResponseWrapper {

        RespostaCacheControlada(HttpServletResponse resposta) {
            super(resposta);
        }

        @Override
        public void addHeader(String nome, String valor) {
            if (HttpHeaders.CACHE_CONTROL.equalsIgnoreCase(nome)) {
                super.setHeader(nome, valor);
                return;
            }
            super.addHeader(nome, valor);
        }
    }
}
