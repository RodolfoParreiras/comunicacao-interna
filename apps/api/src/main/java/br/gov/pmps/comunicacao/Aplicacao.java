package br.gov.pmps.comunicacao;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;
import br.gov.pmps.comunicacao.banco.CriacaoAdministrador;
import br.gov.pmps.comunicacao.banco.SementeDesenvolvimento;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.configuracao.ConfiguracaoAplicacao;
import br.gov.pmps.comunicacao.configuracao.UrlBanco;

/**
 * Ponto de entrada da API. Sem argumentos, aplica as migrações e inicia o servidor HTTP.
 * Comandos: {@code migrar} (somente migrações), {@code criar-administrador} (conta ADMIN interativa, senha temporária gerada)
 * e {@code semear-desenvolvimento} (dados sintéticos de homologação).
 */
@SpringBootConfiguration
@EnableAutoConfiguration(exclude = FlywayAutoConfiguration.class)
@Import(ConfiguracaoAplicacao.class)
public class Aplicacao {

    public static void main(String[] argumentos) {
        Ambiente ambiente = Ambiente.carregar(System.getenv());
        String comando = argumentos.length > 0 ? argumentos[0] : "servidor";
        SpringApplication aplicacao = new SpringApplication(Aplicacao.class);
        aplicacao.setDefaultProperties(propriedades(ambiente));
        aplicacao.addInitializers(contexto -> ((GenericApplicationContext) contexto).registerBean(Ambiente.class, () -> ambiente));
        switch (comando) {
            case "servidor" -> aplicacao.run(argumentos);
            case "migrar" -> {
                aplicacao.setWebApplicationType(WebApplicationType.NONE);
                aplicacao.run().close();
            }
            case "semear-desenvolvimento" -> {
                aplicacao.setWebApplicationType(WebApplicationType.NONE);
                try (ConfigurableApplicationContext contexto = aplicacao.run()) {
                    SementeDesenvolvimento.executar(System.getenv(), contexto.getBean(JdbcClient.class), contexto.getBean(TransactionTemplate.class),
                            contexto.getBean(CodificadorSenha.class));
                }
            }
            case "criar-administrador" -> {
                aplicacao.setWebApplicationType(WebApplicationType.NONE);
                try (ConfigurableApplicationContext contexto = aplicacao.run()) {
                    CriacaoAdministrador.executar(contexto.getBean(JdbcClient.class), contexto.getBean(TransactionTemplate.class),
                            contexto.getBean(CodificadorSenha.class));
                }
            }
            default -> throw new IllegalArgumentException("Comando desconhecido: use servidor, migrar, criar-administrador ou semear-desenvolvimento.");
        }
    }

    static Map<String, Object> propriedades(Ambiente ambiente) {
        UrlBanco banco = UrlBanco.de(ambiente.databaseUrl());
        Map<String, Object> propriedades = new HashMap<>();
        propriedades.put("server.port", ambiente.apiPort());
        propriedades.put("server.address", ambiente.apiHost());
        propriedades.put("spring.datasource.url", banco.jdbcUrl());
        propriedades.put("spring.datasource.username", banco.usuario());
        propriedades.put("spring.datasource.password", banco.senha());
        return propriedades;
    }
}
