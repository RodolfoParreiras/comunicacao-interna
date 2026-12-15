package br.gov.pmps.comunicacao.autenticacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.ConfiguracaoMfa;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.NovaSessao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SetorDisponivel;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioAutenticacao;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.suporte.AplicacaoTeste;
import jakarta.servlet.http.Cookie;

class AutenticacaoTest {

    private static final Ambiente AMBIENTE = AplicacaoTeste.ambiente("SESSION_COOKIE_NAME", "pmps_session", "SESSION_TTL_HOURS", "12",
            "COOKIE_SECURE", "false");
    private static final CodificadorSenha CODIFICADOR = new CodificadorSenhaArgon2();
    private static String hashSenha;

    /** Repositório em memória com uma única conta, como no teste da versão anterior. */
    static class RepositorioMemoria implements RepositorioAutenticacao {
        final List<EventoAutenticacao> eventos = new ArrayList<>();
        String hashToken;
        boolean senhaAlterada;
        UsuarioAutenticacao usuario;

        RepositorioMemoria(UsuarioAutenticacao usuario) {
            this.usuario = usuario;
        }

        public UsuarioAutenticacao buscarUsuarioPorLogin(String login) {
            return login.equals("servidor.teste") ? usuario : null;
        }

        public boolean verificarSenhaUsuario(String usuarioId, String senha) {
            return CODIFICADOR.verificar(usuario == null ? null : usuario.hashSenha(), senha);
        }

        public String buscarSetorPadrao(String usuarioId) {
            return null;
        }

        public void criarSessao(NovaSessao sessao) {
            hashToken = sessao.hashToken();
        }

        public SessaoAutenticada buscarSessao(String hash, Instant agora) {
            if (usuario == null || !hash.equals(hashToken)) {
                return null;
            }
            return new SessaoAutenticada("session-id", Instant.now().plusSeconds(60), null, usuario.paraSessao());
        }

        public List<SetorDisponivel> listarSetoresUsuario(String usuarioId) {
            return List.of();
        }

        public boolean trocarSetorSessao(String hash, String usuarioId, String setorId) {
            return false;
        }

        public String revogarSessao(String hash, Instant revogadaEm) {
            return usuario == null ? null : usuario.id();
        }

        public void alterarSenha(String usuarioId, String hash, String hashTokenAtual, Instant alteradaEm) {
            senhaAlterada = true;
        }

        public void iniciarCadastroMfa(String usuarioId, String segredoCifrado) {
            usuario = comMfa(usuario, false, segredoCifrado);
        }

        public ConfiguracaoMfa obterConfiguracaoMfa(String usuarioId) {
            return usuario == null ? null : new ConfiguracaoMfa(usuario.mfaAtivo(), usuario.segredoMfaCifrado());
        }

        public void ativarMfa(String usuarioId) {
            usuario = comMfa(usuario, true, usuario.segredoMfaCifrado());
        }

        public void registrarEvento(EventoAutenticacao evento) {
            eventos.add(evento);
        }

        private static UsuarioAutenticacao comMfa(UsuarioAutenticacao u, boolean ativo, String segredo) {
            return new UsuarioAutenticacao(u.id(), u.nome(), u.login(), u.email(), u.tipo(), u.ativo(), u.situacao(), u.hashSenha(),
                    u.trocaSenhaObrigatoria(), ativo, segredo);
        }
    }

    @BeforeAll
    static void prepararSenha() {
        hashSenha = CODIFICADOR.gerarHash("senha-de-teste-segura");
    }

    private static UsuarioAutenticacao usuario(TipoUsuario tipo) {
        return new UsuarioAutenticacao("8b7fc38d-5b6c-4e72-b768-d09595a11566", "Servidor de Teste", "servidor.teste", "servidor@pmps.gov.br",
                tipo, true, SituacaoConta.ATIVA, hashSenha, false, false, null);
    }

    private static MockMvc aplicacao(RepositorioMemoria repositorio) {
        return AplicacaoTeste.com(AMBIENTE).autenticacao(repositorio).montar();
    }

    private static MockHttpServletResponse entrar(MockMvc app, String senha, String codigoMfa) throws Exception {
        Map<String, String> corpo = codigoMfa == null ? Map.of("login", "servidor.teste", "password", senha)
                : Map.of("login", "servidor.teste", "password", senha, "mfaCode", codigoMfa);
        return app.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(AplicacaoTeste.corpo(corpo)))
                .andReturn().getResponse();
    }

    private static String cookieSessao(MockHttpServletResponse resposta) {
        String cabecalho = resposta.getHeader("Set-Cookie");
        return cabecalho.substring("pmps_session=".length(), cabecalho.indexOf(';'));
    }

    @Test
    void rejeitaCredenciaisSemRevelarSeAContaExiste() throws Exception {
        RepositorioMemoria repositorio = new RepositorioMemoria(null);
        MockHttpServletResponse resposta = aplicacao(repositorio).perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("login", "inexistente.usuario", "password", "qualquer-senha")))).andReturn().getResponse();

        assertThat(resposta.getStatus()).isEqualTo(401);
        assertThat(AplicacaoTeste.json(resposta).get("error").asText()).isEqualTo("Login ou senha inválidos.");
        assertThat(repositorio.eventos.getLast().tipo()).isEqualTo(TipoEventoAutenticacao.LOGIN_FALHA);
    }

    @Test
    void bloqueiaTentativasAutomatizadasRepetidasContraAMesmaConta() throws Exception {
        MockMvc app = aplicacao(new RepositorioMemoria(usuario(TipoUsuario.USUARIO)));
        List<MockHttpServletResponse> respostas = new ArrayList<>();
        for (int tentativa = 0; tentativa < 6; tentativa++) {
            respostas.add(entrar(app, "senha-incorreta", null));
        }

        assertThat(respostas.subList(0, 5)).allSatisfy(resposta -> assertThat(resposta.getStatus()).isEqualTo(401));
        assertThat(respostas.get(5).getStatus()).isEqualTo(429);
        assertThat(AplicacaoTeste.json(respostas.get(5)).get("statusCode").asInt()).isEqualTo(429);
        assertThat(AplicacaoTeste.json(respostas.get(5)).get("error").asText()).isEqualTo("Muitas tentativas. Aguarde antes de tentar novamente.");
    }

    @Test
    void criaSessaoOpacaEmCookieProtegido() throws Exception {
        RepositorioMemoria repositorio = new RepositorioMemoria(usuario(TipoUsuario.USUARIO));
        MockHttpServletResponse resposta = entrar(aplicacao(repositorio), "senha-de-teste-segura", null);

        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(AplicacaoTeste.json(resposta).has("token")).isFalse();
        assertThat(resposta.getHeader("Set-Cookie")).contains("HttpOnly").contains("SameSite=Strict");
        assertThat(repositorio.hashToken).matches("^[a-f0-9]{64}$");
        assertThat(repositorio.eventos.getLast().tipo()).isEqualTo(TipoEventoAutenticacao.LOGIN_SUCESSO);
    }

    @Test
    void negaConsultaSemUmaSessaoValida() throws Exception {
        MockHttpServletResponse resposta = aplicacao(new RepositorioMemoria(usuario(TipoUsuario.USUARIO)))
                .perform(get("/api/v1/auth/session")).andReturn().getResponse();
        assertThat(resposta.getStatus()).isEqualTo(401);
    }

    @Test
    void trocaASenhaAutenticadaERejeitaASenhaInicialPadrao() throws Exception {
        RepositorioMemoria repositorio = new RepositorioMemoria(usuario(TipoUsuario.USUARIO));
        MockMvc app = aplicacao(repositorio);
        Cookie cookie = new Cookie("pmps_session", cookieSessao(entrar(app, "senha-de-teste-segura", null)));
        int rejeitada = trocarSenha(app, cookie, AMBIENTE.initialUserPassword());
        int alterada = trocarSenha(app, cookie, "NovaSenha@123!");

        assertThat(rejeitada).isEqualTo(400);
        assertThat(alterada).isEqualTo(204);
        assertThat(repositorio.senhaAlterada).isTrue();
    }

    @Test
    void exigeNoMinimoOitoCaracteresNaNovaSenha() throws Exception {
        RepositorioMemoria repositorio = new RepositorioMemoria(usuario(TipoUsuario.USUARIO));
        MockMvc app = aplicacao(repositorio);
        Cookie cookie = new Cookie("pmps_session", cookieSessao(entrar(app, "senha-de-teste-segura", null)));

        assertThat(trocarSenha(app, cookie, "Curta@7")).isEqualTo(400);
        assertThat(repositorio.senhaAlterada).isFalse();
        assertThat(trocarSenha(app, cookie, "Senha@08")).isEqualTo(204);
        assertThat(repositorio.senhaAlterada).isTrue();
    }

    private static int trocarSenha(MockMvc app, Cookie cookie, String senha) throws Exception {
        return app.perform(post("/api/v1/auth/password").header("Origin", AplicacaoTeste.ORIGEM).cookie(cookie)
                .contentType(MediaType.APPLICATION_JSON).content(AplicacaoTeste.corpo(Map.of("password", senha, "passwordConfirmation", senha))))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void obrigaAdministradorAAtivarEConfirmarOSegundoFator() throws Exception {
        RepositorioMemoria repositorio = new RepositorioMemoria(usuario(TipoUsuario.ADMINISTRADOR));
        MockMvc app = aplicacao(repositorio);
        Cookie cookie = new Cookie("pmps_session", cookieSessao(entrar(app, "senha-de-teste-segura", null)));
        MockHttpServletResponse cadastro = app.perform(post("/api/v1/auth/mfa/setup").header("Origin", AplicacaoTeste.ORIGEM).cookie(cookie))
                .andReturn().getResponse();
        assertThat(cadastro.getStatus()).isEqualTo(200);
        String segredo = AplicacaoTeste.json(cadastro).get("manualKey").asText();
        assertThat(AplicacaoTeste.json(cadastro).get("qrCodeDataUrl").asText()).startsWith("data:image/png;base64,");

        int confirmado = app.perform(post("/api/v1/auth/mfa/confirm").header("Origin", AplicacaoTeste.ORIGEM).cookie(cookie)
                .contentType(MediaType.APPLICATION_JSON)
                .content(AplicacaoTeste.corpo(Map.of("code", AutenticacaoDoisFatores.totp(segredo, System.currentTimeMillis())))))
                .andReturn().getResponse().getStatus();
        assertThat(confirmado).isEqualTo(204);
        assertThat(repositorio.usuario.mfaAtivo()).isTrue();

        MockHttpServletResponse desafio = entrar(app, "senha-de-teste-segura", null);
        assertThat(desafio.getStatus()).isEqualTo(202);
        assertThat(AplicacaoTeste.json(desafio).get("mfaRequired").asBoolean()).isTrue();
        String codigoValido = AutenticacaoDoisFatores.totp(segredo, System.currentTimeMillis());
        String codigoErrado = codigoValido.equals("000000") ? "111111" : "000000";
        MockHttpServletResponse codigoInvalido = entrar(app, "senha-de-teste-segura", codigoErrado);
        assertThat(codigoInvalido.getStatus()).isEqualTo(401);
        assertThat(AplicacaoTeste.json(codigoInvalido).get("error").asText()).startsWith("Código de autenticação inválido");
        assertThat(AplicacaoTeste.json(codigoInvalido).get("code").asText()).isEqualTo("INVALID_MFA_CODE");
        // Senha errada continua com a mensagem genérica, mesmo quando um código é enviado.
        MockHttpServletResponse senhaErrada = entrar(app, "senha-incorreta-qualquer", codigoValido);
        assertThat(senhaErrada.getStatus()).isEqualTo(401);
        assertThat(AplicacaoTeste.json(senhaErrada).get("error").asText()).isEqualTo("Login ou senha inválidos.");
        MockHttpServletResponse autenticado = entrar(app, "senha-de-teste-segura", codigoValido);
        assertThat(autenticado.getStatus()).isEqualTo(200);
    }

    @Test
    void aplicaCabecalhosDeSegurancaECorsComOrigemFixa() throws Exception {
        MockHttpServletResponse resposta = aplicacao(new RepositorioMemoria(null)).perform(get("/api/v1/auth/session")).andReturn().getResponse();
        assertThat(resposta.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(resposta.getHeader("X-Frame-Options")).isEqualTo("SAMEORIGIN");
        assertThat(resposta.getHeader("Content-Security-Policy")).contains("default-src 'self'");
        assertThat(resposta.getHeader("Access-Control-Allow-Origin")).isEqualTo(AplicacaoTeste.ORIGEM);
    }
}
