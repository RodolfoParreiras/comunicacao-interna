package br.gov.pmps.comunicacao.consentimento;

import java.net.URI;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.Validacao;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.Aceito;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.ListaTermos;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.VersaoTermo;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1")
public class ControladorConsentimento {

    public static final String PERMISSAO = "consent_terms.manage";
    private static final String JSON = "application/json";

    private final ServicoConsentimento consentimento;
    private final ControleAcesso acesso;

    public ControladorConsentimento(ServicoConsentimento consentimento, ControleAcesso acesso) {
        this.consentimento = consentimento;
        this.acesso = acesso;
    }

    /** Aceite da versão vigente pelo próprio usuário: exige apenas sessão válida (é o passo que libera o sistema). */
    @PostMapping("/consent-terms/{termoId}/acceptance")
    public ResponseEntity<Aceito> aceitar(@PathVariable String termoId, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        SessaoAutenticada sessao = acesso.exigirSessaoParaConsentimento(requisicao);
        Validacao.validar(() -> Validacao.uuid(termoId), "Termo inválido.");
        String agente = requisicao.getHeader(HttpHeaders.USER_AGENT);
        Aceito aceito = consentimento.aceitar(termoId, new Ator(sessao.usuario().id(), sessao.setorAtualId()),
                agente == null ? null : agente.substring(0, Math.min(agente.length(), 300)));
        return ResponseEntity.status(201).body(aceito);
    }

    @GetMapping("/consent-terms")
    public ListaTermos listar(HttpServletRequest requisicao) {
        acesso.exigirPermissao(requisicao, PERMISSAO);
        return consentimento.listar();
    }

    @PostMapping(path = "/consent-terms", consumes = JSON)
    public ResponseEntity<VersaoTermo> publicar(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        record Dados(String titulo, String conteudo) {
        }
        Dados dados = Validacao.validar(() -> {
            JsonNode objeto = Validacao.objeto(corpo, "title", "content");
            return new Dados(Validacao.texto(objeto, "title").aparar().tamanho(3, 160).valor(),
                    Validacao.texto(objeto, "content").aparar().tamanho(20, 50_000).valor());
        }, "Dados do termo inválidos.");
        VersaoTermo versao = consentimento.publicar(dados.titulo(), dados.conteudo(), ator);
        return ResponseEntity.created(URI.create("/api/v1/consent-terms/" + versao.id())).body(versao);
    }
}
