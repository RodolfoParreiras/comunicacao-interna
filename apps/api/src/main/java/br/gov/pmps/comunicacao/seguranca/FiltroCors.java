package br.gov.pmps.comunicacao.seguranca;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * CORS restrito à origem exata configurada em WEB_ORIGIN, com credenciais. A origem é sempre informada
 * de forma fixa (sem refletir a origem recebida); mutações ainda validam o cabeçalho Origin em cada rota.
 */
public class FiltroCors extends OncePerRequestFilter {

    private final String origemPermitida;

    public FiltroCors(String origemPermitida) {
        this.origemPermitida = origemPermitida;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        resposta.setHeader("Access-Control-Allow-Origin", origemPermitida);
        resposta.setHeader("Access-Control-Allow-Credentials", "true");
        boolean preflight = "OPTIONS".equals(requisicao.getMethod()) && requisicao.getHeader("Access-Control-Request-Method") != null;
        if (!preflight) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }
        resposta.setHeader("Access-Control-Allow-Methods", "GET,HEAD,PUT,PATCH,POST,DELETE");
        String cabecalhos = requisicao.getHeader("Access-Control-Request-Headers");
        if (cabecalhos != null) {
            resposta.setHeader("Access-Control-Allow-Headers", cabecalhos);
            resposta.setHeader("Vary", "Access-Control-Request-Headers");
        }
        resposta.setHeader("Content-Length", "0");
        resposta.setStatus(204);
    }
}
