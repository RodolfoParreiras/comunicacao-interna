package br.gov.pmps.comunicacao.suporte;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.auditoria.ControladorAuditoria;
import br.gov.pmps.comunicacao.auditoria.RepositorioAuditoria;
import br.gov.pmps.comunicacao.auditoria.ServicoAuditoria;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenhaArgon2;
import br.gov.pmps.comunicacao.autenticacao.ControladorAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioSessao;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ServicoCredenciais;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao;
import br.gov.pmps.comunicacao.autenticacao.SituacaoConta;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.autenticacao.TokenSessao;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.autorizacao.RepositorioAutorizacao;
import br.gov.pmps.comunicacao.comum.ArmazenamentoArquivos;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.comum.TratadorErros;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.consentimento.ControladorConsentimento;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimento;
import br.gov.pmps.comunicacao.consentimento.ServicoConsentimento;
import br.gov.pmps.comunicacao.documento.ControladorDocumentos;
import br.gov.pmps.comunicacao.documento.RepositorioDocumentos;
import br.gov.pmps.comunicacao.documento.ServicoDocumentos;
import br.gov.pmps.comunicacao.organizacao.ControladorOrganizacao;
import br.gov.pmps.comunicacao.organizacao.RepositorioOrganizacao;
import br.gov.pmps.comunicacao.organizacao.ServicoOrganizacao;
import br.gov.pmps.comunicacao.saude.ControladorSaude;
import br.gov.pmps.comunicacao.seguranca.FiltroCabecalhosSeguranca;
import br.gov.pmps.comunicacao.seguranca.FiltroCors;
import br.gov.pmps.comunicacao.seguranca.FiltroLimiteCorpo;
import br.gov.pmps.comunicacao.seguranca.FiltroLimiteRequisicoes;
import br.gov.pmps.comunicacao.seguranca.LimitadorRequisicoes;
import br.gov.pmps.comunicacao.tipodocumental.ControladorTiposDocumentais;
import br.gov.pmps.comunicacao.tipodocumental.RepositorioTiposDocumentais;
import br.gov.pmps.comunicacao.tipodocumental.ServicoTiposDocumentais;

/**
 * Monta a API completa (filtros, controladores e tratador de erros) sobre repositórios falsos, sem banco de dados.
 * Cada montagem tem seu próprio limitador de requisições, como uma nova instância da aplicação.
 */
public final class AplicacaoTeste {

    public static final String ORIGEM = "http://localhost:5173";
    public static final String TOKEN_VALIDO = "valid-token";

    private final Ambiente ambiente;
    private RepositorioAutenticacao autenticacao;
    private RepositorioAutorizacao autorizacao = Falso.neutro(RepositorioAutorizacao.class).criar();
    private RepositorioOrganizacao organizacao = Falso.de(RepositorioOrganizacao.class).criar();
    private RepositorioTiposDocumentais tipos = Falso.de(RepositorioTiposDocumentais.class).criar();
    private RepositorioDocumentos documentos = Falso.de(RepositorioDocumentos.class).criar();
    private RepositorioAuditoria auditoria = Falso.de(RepositorioAuditoria.class).criar();
    /** Neutro: sem termo pendente (termoPendente devolve null). */
    private RepositorioConsentimento consentimento = Falso.neutro(RepositorioConsentimento.class).criar();

    private AplicacaoTeste(Ambiente ambiente) {
        this.ambiente = ambiente;
        this.autenticacao = Falso.neutro(RepositorioAutenticacao.class).criar();
    }

    public static Ambiente ambiente(String... extras) {
        Map<String, String> variaveis = new HashMap<>();
        variaveis.put("NODE_ENV", "test");
        variaveis.put("WEB_ORIGIN", ORIGEM);
        for (int indice = 0; indice < extras.length; indice += 2) {
            variaveis.put(extras[indice], extras[indice + 1]);
        }
        return Ambiente.carregar(variaveis);
    }

    public static AplicacaoTeste com(Ambiente ambiente) {
        return new AplicacaoTeste(ambiente);
    }

    public static AplicacaoTeste padrao() {
        return new AplicacaoTeste(ambiente("UPLOAD_DIR", System.getProperty("java.io.tmpdir") + "/pmps-testes"));
    }

    public AplicacaoTeste autenticacao(RepositorioAutenticacao repositorio) {
        this.autenticacao = repositorio;
        return this;
    }

    public AplicacaoTeste autorizacao(RepositorioAutorizacao repositorio) {
        this.autorizacao = repositorio;
        return this;
    }

    public AplicacaoTeste organizacao(RepositorioOrganizacao repositorio) {
        this.organizacao = repositorio;
        return this;
    }

    public AplicacaoTeste tiposDocumentais(RepositorioTiposDocumentais repositorio) {
        this.tipos = repositorio;
        return this;
    }

    public AplicacaoTeste documentos(RepositorioDocumentos repositorio) {
        this.documentos = repositorio;
        return this;
    }

    public AplicacaoTeste auditoria(RepositorioAuditoria repositorio) {
        this.auditoria = repositorio;
        return this;
    }

    public AplicacaoTeste consentimento(RepositorioConsentimento repositorio) {
        this.consentimento = repositorio;
        return this;
    }

    public MockMvc montar() {
        CodificadorSenha codificador = new CodificadorSenhaArgon2();
        LimitadorRequisicoes limitador = new LimitadorRequisicoes();
        ArmazenamentoArquivos arquivos = new ArmazenamentoArquivos(ambiente.uploadDir());
        ServicoSessao sessoes = new ServicoSessao(autenticacao, autorizacao, codificador, ambiente, consentimento);
        ServicoCredenciais credenciais = new ServicoCredenciais(autenticacao, codificador, ambiente);
        ControleAcesso acesso = new ControleAcesso(ambiente, sessoes, autenticacao, autorizacao, consentimento);
        return MockMvcBuilders.standaloneSetup(
                new ControladorSaude(),
                new ControladorAutenticacao(ambiente, sessoes, credenciais, acesso, limitador),
                new ControladorOrganizacao(new ServicoOrganizacao(organizacao, codificador, arquivos, ambiente), acesso),
                new ControladorTiposDocumentais(new ServicoTiposDocumentais(tipos), acesso),
                new ControladorDocumentos(new ServicoDocumentos(documentos, credenciais, arquivos, ambiente.webOrigin()), acesso),
                new ControladorAuditoria(new ServicoAuditoria(auditoria), acesso),
                new ControladorConsentimento(new ServicoConsentimento(consentimento), acesso))
                .setControllerAdvice(new TratadorErros())
                .setMessageConverters(new ByteArrayHttpMessageConverter(), new StringHttpMessageConverter(StandardCharsets.UTF_8),
                        new MappingJackson2HttpMessageConverter(Json.getInstance()))
                .addFilters(new FiltroCabecalhosSeguranca(), new FiltroCors(ambiente.webOrigin()), new FiltroLimiteCorpo(),
                        new FiltroLimiteRequisicoes(limitador, ambiente.globalRateLimitMax(), ambiente.trustProxy()))
                .build();
    }

    /** Sessão válida para o cookie {@link #TOKEN_VALIDO}, no setor informado. */
    public static SessaoAutenticada sessao(String usuarioId, String setorId, TipoUsuario tipo, boolean mfaAtivo) {
        return new SessaoAutenticada("session", Instant.now().plusSeconds(60), setorId,
                new UsuarioSessao(usuarioId, "Usuário de Teste", null, tipo, true, SituacaoConta.ATIVA, false, mfaAtivo));
    }

    /** Repositório de autenticação que reconhece apenas o cookie {@link #TOKEN_VALIDO}. */
    public static Falso<RepositorioAutenticacao> autenticacaoCom(SessaoAutenticada sessao) {
        String hash = TokenSessao.hash(TOKEN_VALIDO);
        return Falso.neutro(RepositorioAutenticacao.class).quando("buscarSessao", argumentos -> hash.equals(argumentos[0]) ? sessao : null);
    }

    /** Autorização que concede somente as permissões informadas. */
    public static RepositorioAutorizacao permissoes(String... permissoes) {
        java.util.List<String> lista = java.util.List.of(permissoes);
        return Falso.neutro(RepositorioAutorizacao.class)
                .quando("possuiPermissao", argumentos -> lista.contains((String) argumentos[2]))
                .quando("listarPermissoes", argumentos -> lista)
                .criar();
    }

    public static JsonNode json(MockHttpServletResponse resposta) throws Exception {
        return Json.getInstance().readTree(resposta.getContentAsString(StandardCharsets.UTF_8));
    }

    public static String corpo(Object valor) {
        return Json.escrever(valor);
    }
}
