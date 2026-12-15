package br.gov.pmps.comunicacao.autenticacao;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.RespostaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ServicoCredenciais.CadastroMfa;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao.CodigoMfaInvalido;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao.LoginConcluido;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao.ResultadoLogin;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao.SegundoFatorNecessario;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Textos;
import br.gov.pmps.comunicacao.comum.Validacao;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.seguranca.EnderecoCliente;
import br.gov.pmps.comunicacao.seguranca.LimitadorRequisicoes;
import br.gov.pmps.comunicacao.seguranca.RegraLimite;
import jakarta.servlet.http.HttpServletRequest;

/** Camada web da autenticação: valida a entrada, aplica limites e cookies; as regras ficam nos serviços. */
@RestController
@RequestMapping("/api/v1/auth")
public class ControladorAutenticacao {

    private static final Pattern CODIGO_MFA = Pattern.compile("^\\d{6}$");
    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    private record DadosLogin(String login, String senha, String codigoMfa) {
    }

    private final Ambiente ambiente;
    private final ServicoSessao sessoes;
    private final ServicoCredenciais credenciais;
    private final ControleAcesso acesso;
    private final LimitadorRequisicoes limitador;

    public ControladorAutenticacao(Ambiente ambiente, ServicoSessao sessoes, ServicoCredenciais credenciais, ControleAcesso acesso,
            LimitadorRequisicoes limitador) {
        this.ambiente = ambiente;
        this.sessoes = sessoes;
        this.credenciais = credenciais;
        this.acesso = acesso;
        this.limitador = limitador;
    }

    @PostMapping(path = "/login", consumes = JSON)
    public ResponseEntity<Object> entrar(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        // Limite por conta: tentativas contra o mesmo login são contadas juntas, de qualquer origem.
        limitador.registrar(RegraLimite.LOGIN, "login:" + chaveLogin(corpo, requisicao));
        DadosLogin dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "login", "password", "mfaCode");
            return new DadosLogin(
                    Validacao.texto(objeto, "login").aparar().minusculo().tamanho(3, 80).valor(),
                    Validacao.texto(objeto, "password").tamanho(1, 1024).valor(),
                    Validacao.texto(objeto, "mfaCode").opcional().aparar().padrao(CODIGO_MFA).valor());
        }, "Dados de acesso inválidos.");

        ResultadoLogin resultado = sessoes.entrar(dados.login(), dados.senha(), agenteUsuario(requisicao), dados.codigoMfa());
        if (resultado instanceof SegundoFatorNecessario) {
            return ResponseEntity.status(202).body(Map.of("mfaRequired", true));
        }
        if (resultado instanceof CodigoMfaInvalido) {
            throw new ErroHttp(401, "Código de autenticação inválido ou expirado. Confira o aplicativo autenticador e tente novamente.",
                    "INVALID_MFA_CODE");
        }
        if (!(resultado instanceof LoginConcluido concluido)) {
            throw new ErroHttp(401, "Login ou senha inválidos.");
        }
        ResponseCookie cookie = cookieSessao(concluido.token()).maxAge(Duration.ofHours(ambiente.sessionTtlHours())).build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(sessoes.descrever(concluido.sessao()));
    }

    @GetMapping("/session")
    public RespostaSessao sessao(HttpServletRequest requisicao) {
        return sessoes.descrever(sessoes.exigirSessao(acesso.tokenDaRequisicao(requisicao)));
    }

    @PostMapping(path = "/password", consumes = JSON)
    public ResponseEntity<Void> trocarSenha(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        String token = acesso.tokenDaRequisicao(requisicao);
        SessaoAutenticada sessao = sessoes.exigirSessao(token);
        String senha = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "password", "passwordConfirmation");
            String nova = Validacao.texto(objeto, "password").tamanho(8, 128).valor();
            String confirmacao = Validacao.texto(objeto, "passwordConfirmation").tamanho(8, 128).valor();
            Validacao.exigir(nova.equals(confirmacao));
            return nova;
        }, "Use uma nova senha com pelo menos 8 caracteres, diferente da senha inicial.");
        credenciais.trocarSenha(sessao, token, senha);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mfa/setup")
    public Map<String, String> iniciarMfa(HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        CadastroMfa cadastro = credenciais.iniciarMfa(sessoes.exigirSessao(acesso.tokenDaRequisicao(requisicao)));
        return Map.of("manualKey", cadastro.chaveManual(), "qrCodeDataUrl", cadastro.qrCodeDataUrl());
    }

    @PostMapping(path = "/mfa/confirm", consumes = JSON)
    public ResponseEntity<Void> confirmarMfa(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        SessaoAutenticada sessao = sessoes.exigirSessao(acesso.tokenDaRequisicao(requisicao));
        String codigo;
        try {
            codigo = Validacao.texto(Validacao.objeto(corpo, "code"), "code").aparar().padrao(CODIGO_MFA).valor();
        } catch (Validacao.ErroValidacao erro) {
            codigo = null;
        }
        credenciais.confirmarMfa(sessao, codigo);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/unit", consumes = JSON)
    public Map<String, Object> trocarSetor(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        if (!mesmaOrigemOuSemCookie(requisicao)) {
            throw ErroHttp.proibido("Origem não autorizada.");
        }
        String token = acesso.tokenDaRequisicao(requisicao);
        sessoes.exigirSessao(token);
        String setorId = Validacao.validar(() -> Validacao.texto(Validacao.objeto(corpo, "unitId"), "unitId").uuid().valor(), "Setor inválido.");
        List<String> permissoes = sessoes.trocarSetor(token, setorId);
        return Mapas.de("currentUnitId", setorId, "permissions", permissoes);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> sair(HttpServletRequest requisicao) {
        if (!mesmaOrigemOuSemCookie(requisicao)) {
            throw ErroHttp.proibido("Origem da requisição não autorizada.");
        }
        sessoes.sair(acesso.tokenDaRequisicao(requisicao), agenteUsuario(requisicao));
        ResponseCookie cookie = cookieSessao("").maxAge(0).build();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }

    private ResponseCookie.ResponseCookieBuilder cookieSessao(String valor) {
        return ResponseCookie.from(ambiente.sessionCookieName(), valor)
                .path("/")
                .httpOnly(true)
                .sameSite("Strict")
                .secure(ambiente.cookieSecure());
    }

    private boolean mesmaOrigemOuSemCookie(HttpServletRequest requisicao) {
        return requisicao.getHeader("Cookie") == null || ambiente.webOrigin().equals(requisicao.getHeader("Origin"));
    }

    private String chaveLogin(JsonNode corpo, HttpServletRequest requisicao) {
        JsonNode login = corpo != null && corpo.isObject() ? corpo.get("login") : null;
        String valor = login == null || login.isNull() ? "" : login.isTextual() ? login.textValue() : login.toString();
        String normalizado = Textos.aparar(valor).toLowerCase(Locale.ROOT);
        return normalizado.isEmpty() ? EnderecoCliente.de(requisicao, ambiente.trustProxy()) : normalizado;
    }

    static String agenteUsuario(HttpServletRequest requisicao) {
        String agente = requisicao.getHeader("User-Agent");
        return agente == null ? null : agente.substring(0, Math.min(agente.length(), 255));
    }
}
