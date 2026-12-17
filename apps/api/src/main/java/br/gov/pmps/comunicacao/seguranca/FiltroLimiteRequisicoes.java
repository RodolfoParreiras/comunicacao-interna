package br.gov.pmps.comunicacao.seguranca;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.web.filter.OncePerRequestFilter;

import br.gov.pmps.comunicacao.comum.ErroLimiteRequisicoes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limitação por IP: rotas sensíveis têm regra própria e as demais compartilham o limite global por minuto.
 * O login é limitado no controlador, porque a chave depende da conta informada no corpo.
 */
public class FiltroLimiteRequisicoes extends OncePerRequestFilter {

    private record Rota(String metodo, Pattern caminho, RegraLimite regra) {
    }

    private static final List<Rota> ROTAS = List.of(
            new Rota("POST", Pattern.compile("^/api/v1/auth/password$"), RegraLimite.TROCA_SENHA),
            new Rota("POST", Pattern.compile("^/api/v1/auth/mfa/setup$"), RegraLimite.CADASTRO_MFA),
            new Rota("POST", Pattern.compile("^/api/v1/auth/mfa/confirm$"), RegraLimite.CONFIRMACAO_MFA),
            new Rota("PUT", Pattern.compile("^/api/v1/organization/institution/crest$"), RegraLimite.BRASAO),
            new Rota("GET", Pattern.compile("^/api/v1/document-validation/[^/]+$"), RegraLimite.VALIDACAO_PUBLICA),
            new Rota("GET", Pattern.compile("^/api/v1/document-validation/[^/]+/qr$"), RegraLimite.QR_VALIDACAO),
            new Rota("POST", Pattern.compile("^/api/v1/documents/[^/]+/sign$"), RegraLimite.ASSINATURA),
            new Rota("POST", Pattern.compile("^/api/v1/documents/[^/]+/cancel$"), RegraLimite.CANCELAMENTO));

    private final LimitadorRequisicoes limitador;
    private final RegraLimite regraGlobal;
    private final boolean confiarNoProxy;

    public FiltroLimiteRequisicoes(LimitadorRequisicoes limitador, int maximoGlobal, boolean confiarNoProxy) {
        this.limitador = limitador;
        this.regraGlobal = RegraLimite.global(maximoGlobal);
        this.confiarNoProxy = confiarNoProxy;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String metodo = requisicao.getMethod();
        String caminho = requisicao.getRequestURI();
        boolean isenta = "OPTIONS".equals(metodo)
                || ("GET".equals(metodo) && "/api/v1/health".equals(caminho))
                || ("POST".equals(metodo) && "/api/v1/auth/login".equals(caminho));
        if (!isenta) {
            RegraLimite regra = ROTAS.stream()
                    .filter(rota -> rota.metodo().equals(metodo) && rota.caminho().matcher(caminho).matches())
                    .map(Rota::regra)
                    .findFirst()
                    .orElse(regraGlobal);
            try {
                limitador.registrar(regra, EnderecoCliente.de(requisicao, confiarNoProxy));
            } catch (ErroLimiteRequisicoes erro) {
                resposta.setHeader("Retry-After", String.valueOf(erro.getSegundosParaNovaTentativa()));
                RespostaFiltro.json(resposta, 429, ErroLimiteRequisicoes.corpo());
                return;
            }
        }
        cadeia.doFilter(requisicao, resposta);
    }
}
