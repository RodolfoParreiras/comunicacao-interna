package br.gov.pmps.comunicacao.tipodocumental;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.Validacao;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/document-types")
public class ControladorTiposDocumentais {

    private static final Pattern CODIGO = Pattern.compile("^[A-Z0-9_-]{2,20}$");
    private static final String PERMISSAO = "document_types.manage";
    private static final String MENSAGEM_INVALIDA = "Dados do tipo documental inválidos.";

    private static final String[] CAMPOS = { "name", "code", "description", "numberingScope", "annualReset", "templateBody", "active" };

    private final ServicoTiposDocumentais tipos;
    private final ControleAcesso acesso;

    public ControladorTiposDocumentais(ServicoTiposDocumentais tipos, ControleAcesso acesso) {
        this.tipos = tipos;
        this.acesso = acesso;
    }

    @GetMapping
    public List<TipoDocumental> listar(HttpServletRequest requisicao) {
        acesso.exigirPermissao(requisicao, PERMISSAO);
        return tipos.listar();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> criar(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        TipoDocumental dados = Validacao.validar(() -> ler(Validacao.objeto(corpo, CAMPOS)), MENSAGEM_INVALIDA);
        return ResponseEntity.status(201).body(tipos.criar(dados, ator));
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> atualizar(@PathVariable String id, @RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        TipoDocumental dados = Validacao.validar(() -> {
            Validacao.uuid(id);
            return ler(Validacao.objeto(corpo, CAMPOS));
        }, MENSAGEM_INVALIDA);
        tipos.atualizar(id, dados, ator);
        return ResponseEntity.noContent().build();
    }

    private static TipoDocumental ler(JsonNode objeto) {
        return new TipoDocumental(
                null,
                Validacao.texto(objeto, "name").aparar().tamanho(2, 160).valor(),
                Validacao.texto(objeto, "code").aparar().maiusculo().padrao(CODIGO).valor(),
                Validacao.texto(objeto, "description").opcional().aparar().maximo(500).valor(),
                Validacao.texto(objeto, "numberingScope").entre(Set.of("GLOBAL", "SECRETARIAT", "UNIT")).valor(),
                Validacao.logico(objeto, "annualReset", null),
                Validacao.texto(objeto, "templateBody").opcional().aparar().maximo(20_000).valor(),
                Validacao.logico(objeto, "active", true));
    }
}
