package br.gov.pmps.comunicacao.configuracao;

import javax.sql.DataSource;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.gov.pmps.comunicacao.auditoria.ControladorAuditoria;
import br.gov.pmps.comunicacao.auditoria.RepositorioAuditoria;
import br.gov.pmps.comunicacao.auditoria.RepositorioAuditoriaJdbc;
import br.gov.pmps.comunicacao.auditoria.ServicoAuditoria;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenhaArgon2;
import br.gov.pmps.comunicacao.autenticacao.ControladorAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacaoJdbc;
import br.gov.pmps.comunicacao.autenticacao.ServicoSessao;
import br.gov.pmps.comunicacao.autenticacao.ServicoCredenciais;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.consentimento.ControladorConsentimento;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimento;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimentoJdbc;
import br.gov.pmps.comunicacao.consentimento.ServicoConsentimento;
import br.gov.pmps.comunicacao.autorizacao.RepositorioAutorizacao;
import br.gov.pmps.comunicacao.autorizacao.RepositorioAutorizacaoJdbc;
import br.gov.pmps.comunicacao.banco.MigracaoBanco;
import br.gov.pmps.comunicacao.comum.ArmazenamentoArquivos;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.comum.TratadorErros;
import br.gov.pmps.comunicacao.documento.ControladorDocumentos;
import br.gov.pmps.comunicacao.documento.RepositorioDocumentos;
import br.gov.pmps.comunicacao.documento.RepositorioDocumentosJdbc;
import br.gov.pmps.comunicacao.documento.ServicoDocumentos;
import br.gov.pmps.comunicacao.organizacao.ControladorOrganizacao;
import br.gov.pmps.comunicacao.organizacao.RepositorioOrganizacao;
import br.gov.pmps.comunicacao.organizacao.RepositorioOrganizacaoJdbc;
import br.gov.pmps.comunicacao.organizacao.ServicoOrganizacao;
import br.gov.pmps.comunicacao.saude.ControladorSaude;
import br.gov.pmps.comunicacao.seguranca.FiltroCabecalhosSeguranca;
import br.gov.pmps.comunicacao.seguranca.FiltroCors;
import br.gov.pmps.comunicacao.seguranca.FiltroLimiteCorpo;
import br.gov.pmps.comunicacao.seguranca.FiltroLimiteRequisicoes;
import br.gov.pmps.comunicacao.seguranca.LimitadorRequisicoes;
import br.gov.pmps.comunicacao.tipodocumental.ControladorTiposDocumentais;
import br.gov.pmps.comunicacao.tipodocumental.RepositorioTiposDocumentais;
import br.gov.pmps.comunicacao.tipodocumental.RepositorioTiposDocumentaisJdbc;
import br.gov.pmps.comunicacao.tipodocumental.ServicoTiposDocumentais;

/**
 * Montagem explícita das camadas (sem varredura automática): repositórios JDBC → serviços (regras de negócio) →
 * controle de acesso e controladores (HTTP), e os filtros HTTP na ordem cabeçalhos de segurança → CORS → limite de corpo → limite de requisições.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracaoAplicacao {

    @Bean
    @Primary
    public ObjectMapper conversorJson() {
        return Json.getInstance();
    }

    @Bean(initMethod = "executar")
    public MigracaoBanco migracaoBanco(DataSource fonte, JdbcClient banco, TransactionTemplate transacao) {
        return new MigracaoBanco(fonte, banco, transacao);
    }

    @Bean
    public CodificadorSenha codificadorSenha() {
        return new CodificadorSenhaArgon2();
    }

    @Bean
    public LimitadorRequisicoes limitadorRequisicoes() {
        return new LimitadorRequisicoes();
    }

    @Bean
    public ArmazenamentoArquivos armazenamentoArquivos(Ambiente ambiente) {
        return new ArmazenamentoArquivos(ambiente.uploadDir());
    }

    // ------------------------------------------------------------ repositórios (dependem das migrações aplicadas)

    @Bean
    public RepositorioAutenticacao repositorioAutenticacao(MigracaoBanco migracao, JdbcClient banco, TransactionTemplate transacao,
            CodificadorSenha codificador) {
        return new RepositorioAutenticacaoJdbc(banco, transacao, codificador);
    }

    @Bean
    public RepositorioAutorizacao repositorioAutorizacao(MigracaoBanco migracao, JdbcClient banco) {
        return new RepositorioAutorizacaoJdbc(banco);
    }

    @Bean
    public RepositorioOrganizacao repositorioOrganizacao(MigracaoBanco migracao, JdbcClient banco, TransactionTemplate transacao) {
        return new RepositorioOrganizacaoJdbc(banco, transacao);
    }

    @Bean
    public RepositorioTiposDocumentais repositorioTiposDocumentais(MigracaoBanco migracao, JdbcClient banco, TransactionTemplate transacao) {
        return new RepositorioTiposDocumentaisJdbc(banco, transacao);
    }

    @Bean
    public RepositorioDocumentos repositorioDocumentos(MigracaoBanco migracao, JdbcClient banco, TransactionTemplate transacao, Ambiente ambiente) {
        return new RepositorioDocumentosJdbc(banco, transacao, ambiente.documentSigningSecret());
    }

    @Bean
    public RepositorioAuditoria repositorioAuditoria(MigracaoBanco migracao, JdbcClient banco) {
        return new RepositorioAuditoriaJdbc(banco);
    }

    @Bean
    public RepositorioConsentimento repositorioConsentimento(MigracaoBanco migracao, JdbcClient banco, TransactionTemplate transacao) {
        return new RepositorioConsentimentoJdbc(banco, transacao);
    }

    // ------------------------------------------------------------ serviços (regras de negócio, sem HTTP)

    @Bean
    public ServicoSessao servicoSessao(RepositorioAutenticacao autenticacao, RepositorioAutorizacao autorizacao, CodificadorSenha codificador,
            Ambiente ambiente, RepositorioConsentimento consentimento) {
        return new ServicoSessao(autenticacao, autorizacao, codificador, ambiente, consentimento);
    }

    @Bean
    public ServicoConsentimento servicoConsentimento(RepositorioConsentimento repositorio) {
        return new ServicoConsentimento(repositorio);
    }

    @Bean
    public ServicoCredenciais servicoCredenciais(RepositorioAutenticacao autenticacao, CodificadorSenha codificador, Ambiente ambiente) {
        return new ServicoCredenciais(autenticacao, codificador, ambiente);
    }

    @Bean
    public ServicoOrganizacao servicoOrganizacao(RepositorioOrganizacao organizacao, CodificadorSenha codificador, ArmazenamentoArquivos arquivos,
            Ambiente ambiente) {
        return new ServicoOrganizacao(organizacao, codificador, arquivos, ambiente);
    }

    @Bean
    public ServicoTiposDocumentais servicoTiposDocumentais(RepositorioTiposDocumentais repositorio) {
        return new ServicoTiposDocumentais(repositorio);
    }

    @Bean
    public ServicoDocumentos servicoDocumentos(RepositorioDocumentos documentos, ServicoCredenciais credenciais, ArmazenamentoArquivos arquivos,
            Ambiente ambiente) {
        return new ServicoDocumentos(documentos, credenciais, arquivos, ambiente.webOrigin());
    }

    @Bean
    public ServicoAuditoria servicoAuditoria(RepositorioAuditoria repositorio) {
        return new ServicoAuditoria(repositorio);
    }

    // ------------------------------------------------------------ camada web (controle de acesso, controladores, erros)

    @Bean
    public ControleAcesso controleAcesso(Ambiente ambiente, ServicoSessao sessoes, RepositorioAutenticacao autenticacao,
            RepositorioAutorizacao autorizacao, RepositorioConsentimento consentimento) {
        return new ControleAcesso(ambiente, sessoes, autenticacao, autorizacao, consentimento);
    }

    @Bean
    public TratadorErros tratadorErros() {
        return new TratadorErros();
    }

    @Bean
    public ControladorSaude controladorSaude() {
        return new ControladorSaude();
    }

    @Bean
    public ControladorAutenticacao controladorAutenticacao(Ambiente ambiente, ServicoSessao sessoes, ServicoCredenciais credenciais,
            ControleAcesso acesso, LimitadorRequisicoes limitador) {
        return new ControladorAutenticacao(ambiente, sessoes, credenciais, acesso, limitador);
    }

    @Bean
    public ControladorOrganizacao controladorOrganizacao(ServicoOrganizacao organizacao, ControleAcesso acesso) {
        return new ControladorOrganizacao(organizacao, acesso);
    }

    @Bean
    public ControladorTiposDocumentais controladorTiposDocumentais(ServicoTiposDocumentais tipos, ControleAcesso acesso) {
        return new ControladorTiposDocumentais(tipos, acesso);
    }

    @Bean
    public ControladorDocumentos controladorDocumentos(ServicoDocumentos documentos, ControleAcesso acesso) {
        return new ControladorDocumentos(documentos, acesso);
    }

    @Bean
    public ControladorAuditoria controladorAuditoria(ServicoAuditoria auditoria, ControleAcesso acesso) {
        return new ControladorAuditoria(auditoria, acesso);
    }

    @Bean
    public ControladorConsentimento controladorConsentimento(ServicoConsentimento consentimento, ControleAcesso acesso) {
        return new ControladorConsentimento(consentimento, acesso);
    }

    // ------------------------------------------------------------ filtros HTTP

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> filtroCabecalhos() {
        return registrar(new FiltroCabecalhosSeguranca(), 1);
    }

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> filtroCors(Ambiente ambiente) {
        return registrar(new FiltroCors(ambiente.webOrigin()), 2);
    }

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> filtroLimiteCorpo() {
        return registrar(new FiltroLimiteCorpo(), 3);
    }

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> filtroLimiteRequisicoes(LimitadorRequisicoes limitador, Ambiente ambiente) {
        return registrar(new FiltroLimiteRequisicoes(limitador, ambiente.globalRateLimitMax(), ambiente.trustProxy()), 4);
    }

    private static FilterRegistrationBean<OncePerRequestFilter> registrar(OncePerRequestFilter filtro, int ordem) {
        FilterRegistrationBean<OncePerRequestFilter> registro = new FilterRegistrationBean<>(filtro);
        registro.setOrder(ordem);
        return registro;
    }
}
