package br.gov.pmps.comunicacao.seguranca;

import java.io.IOException;
import java.util.Map;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limita o tamanho do corpo das requisições: 2 MB para o brasão e 1 MB nas demais rotas.
 * O limite vale tanto pelo Content-Length declarado quanto pelo volume efetivamente lido.
 */
public class FiltroLimiteCorpo extends OncePerRequestFilter {

    private static final long UM_MEGABYTE = 1024L * 1024L;
    private static final Map<String, Long> LIMITES_FIXOS = Map.of("/api/v1/organization/institution/crest", 2 * UM_MEGABYTE);

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        long limite = limite(requisicao.getRequestURI());
        long declarado = requisicao.getContentLengthLong();
        if (declarado > limite) {
            RespostaFiltro.json(resposta, 413, Map.of("error", "Conteúdo acima do limite permitido."));
            return;
        }
        cadeia.doFilter(new RequisicaoLimitada(requisicao, limite), resposta);
    }

    static long limite(String caminho) {
        return LIMITES_FIXOS.getOrDefault(caminho, UM_MEGABYTE);
    }

    private static final class RequisicaoLimitada extends HttpServletRequestWrapper {
        private final long limite;
        private ServletInputStream fluxo;

        private RequisicaoLimitada(HttpServletRequest requisicao, long limite) {
            super(requisicao);
            this.limite = limite;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (fluxo == null) {
                ServletInputStream original = super.getInputStream();
                fluxo = new ServletInputStream() {
                    private long lidos;

                    @Override
                    public int read() throws IOException {
                        int valor = original.read();
                        if (valor >= 0) {
                            contar(1);
                        }
                        return valor;
                    }

                    @Override
                    public int read(byte[] destino, int deslocamento, int tamanho) throws IOException {
                        int quantidade = original.read(destino, deslocamento, tamanho);
                        if (quantidade > 0) {
                            contar(quantidade);
                        }
                        return quantidade;
                    }

                    private void contar(long quantidade) throws IOException {
                        lidos += quantidade;
                        if (lidos > limite) {
                            throw new IOException("Conteúdo acima do limite permitido.");
                        }
                    }

                    @Override
                    public boolean isFinished() {
                        return original.isFinished();
                    }

                    @Override
                    public boolean isReady() {
                        return original.isReady();
                    }

                    @Override
                    public void setReadListener(ReadListener ouvinte) {
                        original.setReadListener(ouvinte);
                    }
                };
            }
            return fluxo;
        }
    }
}
