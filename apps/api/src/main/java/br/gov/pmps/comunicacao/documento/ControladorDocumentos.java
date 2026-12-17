package br.gov.pmps.comunicacao.documento;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;

import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.comum.Textos;
import br.gov.pmps.comunicacao.comum.Validacao;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AnexoArmazenado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Assinado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Cientificado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DadosRascunho;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Enviado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificador;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificadores;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.OpcoesDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PaginaDocumentos;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Painel;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RelatorioOperacional;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.ValidacaoAssinatura;
import br.gov.pmps.comunicacao.documento.ServicoDocumentos.ArquivoAnexo;
import br.gov.pmps.comunicacao.documento.ServicoDocumentos.ConsultaDocumentos;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Camada web dos documentos: autoriza pelo setor ativo, valida a entrada (campos e parâmetros em lista fechada) e
 * traduz o resultado do {@link ServicoDocumentos} em respostas HTTP. Nenhuma regra de negócio fica aqui.
 */
@RestController
@RequestMapping("/api/v1")
public class ControladorDocumentos {

    private static final Pattern CODIGO_VALIDACAO = Pattern.compile("^[A-F0-9]{16}$");
    private static final String LEITURA = "document.read";
    private static final String DOCUMENTO_INVALIDO = "Documento inválido.";
    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;
    private static final String[] CAMPOS_RASCUNHO = { "documentTypeId", "subject", "content", "deadline", "sendToAllUnits", "recipients" };
    private static final String[] PARAMETROS_LISTAGEM = { "box", "query", "bodyQuery", "documentTypeId", "originUnitId", "recipientUnitId",
            "attention", "dateFrom", "dateTo", "page", "pageSize" };

    private final ServicoDocumentos documentos;
    private final ControleAcesso acesso;

    public ControladorDocumentos(ServicoDocumentos documentos, ControleAcesso acesso) {
        this.documentos = documentos;
        this.acesso = acesso;
    }

    // ---------------------------------------------------------------- consultas

    @GetMapping("/documents/options")
    public OpcoesDocumento opcoes(HttpServletRequest requisicao) {
        return documentos.obterOpcoes(acesso.exigirAtor(requisicao, LEITURA));
    }

    @GetMapping("/documents")
    public PaginaDocumentos listar(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        ConsultaDocumentos dados = Validacao.validar(() -> {
            Validacao.parametros(consulta, PARAMETROS_LISTAGEM);
            String inicio = Validacao.texto(consulta.get("dateFrom")).opcional().data().valor();
            String fim = Validacao.texto(consulta.get("dateTo")).opcional().data().valor();
            return new ConsultaDocumentos(
                    Validacao.texto(consulta.get("box")).opcional().entre(Set.of("inbox", "sent", "drafts", "signatures", "cancelled", "all")).padraoSeAusente("inbox").valor(),
                    Validacao.texto(consulta.get("query")).opcional().aparar().maximo(200).valor(),
                    Validacao.texto(consulta.get("bodyQuery")).opcional().aparar().maximo(500).valor(),
                    Validacao.texto(consulta.get("documentTypeId")).opcional().uuid().valor(),
                    Validacao.texto(consulta.get("originUnitId")).opcional().uuid().valor(),
                    Validacao.texto(consulta.get("recipientUnitId")).opcional().uuid().valor(),
                    Validacao.texto(consulta.get("attention")).opcional().entre(Set.of("unread", "awaitingAcknowledgement", "dueSoon", "overdue")).valor(),
                    inicio == null ? null : dia(inicio, true),
                    fim == null ? null : dia(fim, false),
                    Validacao.inteiroConsulta(consulta.get("page"), 1, Integer.MAX_VALUE, 1),
                    Validacao.inteiroConsulta(consulta.get("pageSize"), 5, 50, 10));
        }, "Filtros de consulta inválidos.");
        return documentos.listar(dados, ator);
    }

    @GetMapping("/documents-dashboard")
    public Painel painel(HttpServletRequest requisicao) {
        return documentos.obterPainel(acesso.exigirAtor(requisicao, LEITURA));
    }

    @GetMapping("/documents/{id}")
    public DetalheDocumento detalhe(@PathVariable String id, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        exigirUuid(id, DOCUMENTO_INVALIDO);
        return documentos.obterPorId(id, ator);
    }

    @GetMapping("/reports/unit")
    public RelatorioOperacional relatorio(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, "reports.unit");
        Instant[] periodo = periodoRelatorio(consulta);
        return documentos.obterRelatorio(periodo[0], periodo[1], ator);
    }

    @GetMapping("/reports/unit.csv")
    public ResponseEntity<byte[]> relatorioCsv(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, "reports.unit");
        Instant[] periodo = periodoRelatorio(consulta);
        ArquivoGerado csv = documentos.exportarRelatorio(periodo[0], periodo[1], consulta.get("dateFrom") + "-" + consulta.get("dateTo"), ator);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, csv.tipoMime())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + csv.nome() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(csv.conteudo());
    }

    // ---------------------------------------------------------------- validação pública

    @GetMapping("/document-validation/{codigo}")
    public ValidacaoAssinatura validar(@PathVariable String codigo) {
        return documentos.validarAssinatura(codigoValidacao(codigo));
    }

    @GetMapping("/document-validation/{codigo}/qr")
    public ResponseEntity<byte[]> qrValidacao(@PathVariable String codigo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "image/png")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
                .body(documentos.qrCodeValidacao(codigoValidacao(codigo)));
    }

    // ---------------------------------------------------------------- arquivos

    @GetMapping("/documents/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String id, @RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        exigirUuid(id, DOCUMENTO_INVALIDO);
        Validacao.validar(() -> Validacao.parametros(consulta, "print"), DOCUMENTO_INVALIDO);
        ArquivoGerado pdf = documentos.gerarPdf(id, ator);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, pdf.tipoMime())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + pdf.nome() + "\"; filename*=UTF-8''" + Textos.codificarComponenteUri(pdf.nome()))
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(pdf.conteudo());
    }

    @GetMapping("/documents/{id}/crest")
    public ResponseEntity<byte[]> brasao(@PathVariable String id, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        exigirUuid(id, DOCUMENTO_INVALIDO);
        ArquivoGerado brasao = documentos.obterBrasao(id, ator);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, brasao.tipoMime())
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=86400")
                .body(brasao.conteudo());
    }

    /** Anexos não são mais recebidos; os já registrados continuam disponíveis para download. */
    @GetMapping("/document-attachments/{id}")
    public ResponseEntity<byte[]> baixarAnexo(@PathVariable String id, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        exigirUuid(id, "Anexo inválido.");
        ArquivoAnexo arquivo = documentos.baixarAnexo(id, ator);
        AnexoArmazenado anexo = arquivo.anexo();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, anexo.tipoMime())
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(anexo.tamanho()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + NomeArquivoDocumento.asciiAnexo(anexo.nomeOriginal())
                        + "\"; filename*=UTF-8''" + Textos.codificarComponenteUri(anexo.nomeOriginal()))
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(arquivo.conteudo());
    }

    // ---------------------------------------------------------------- ciclo de vida

    @PostMapping(path = "/documents", consumes = JSON)
    public ResponseEntity<Identificador> criar(@RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.create");
        DadosRascunho dados = Validacao.validar(() -> lerRascunho(Validacao.objeto(corpo, CAMPOS_RASCUNHO)), "Dados do documento inválidos.");
        return criado(documentos.criarRascunho(dados, ator));
    }

    @PutMapping(path = "/documents/{id}", consumes = JSON)
    public ResponseEntity<Void> atualizar(@PathVariable String id, @RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.create");
        DadosRascunho dados = Validacao.validar(() -> {
            Validacao.uuid(id);
            return lerRascunho(Validacao.objeto(corpo, CAMPOS_RASCUNHO));
        }, "Dados do documento inválidos.");
        documentos.atualizarRascunho(id, dados, ator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/documents/{id}/send")
    public Enviado enviar(@PathVariable String id, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.send");
        exigirUuid(id, DOCUMENTO_INVALIDO);
        return documentos.enviar(id, ator);
    }

    @PostMapping("/documents/{id}/acknowledge")
    public Cientificado registrarCiencia(@PathVariable String id, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, LEITURA);
        exigirUuid(id, DOCUMENTO_INVALIDO);
        return documentos.registrarCiencia(id, ator);
    }

    @PostMapping("/documents/{id}/reply")
    public ResponseEntity<Identificador> responder(@PathVariable String id, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.respond");
        exigirUuid(id, DOCUMENTO_INVALIDO);
        return criado(documentos.responder(id, ator));
    }

    @PostMapping(path = "/documents/{id}/signature-requests", consumes = JSON)
    public ResponseEntity<Identificadores> solicitarAssinaturas(@PathVariable String id, @RequestBody(required = false) JsonNode corpo,
            HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.create");
        List<String> setores = Validacao.validar(() -> {
            Validacao.uuid(id);
            List<String> ids = new ArrayList<>();
            for (JsonNode item : Validacao.lista(Validacao.objeto(corpo, "unitIds"), "unitIds", 1, 20)) {
                Validacao.exigir(item.isTextual());
                ids.add(Validacao.uuid(item.textValue()));
            }
            return ids;
        }, "Selecione ao menos um setor válido para assinar.");
        return ResponseEntity.status(201).body(documentos.solicitarAssinaturas(id, setores, ator));
    }

    @PostMapping("/documents/{id}/signature-requests/{solicitacaoId}/cancel")
    public ResponseEntity<Void> cancelarSolicitacao(@PathVariable String id, @PathVariable String solicitacaoId, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.create");
        if (!Validacao.ehUuid(id) || !Validacao.ehUuid(solicitacaoId)) {
            throw ErroHttp.requisicaoInvalida("Solicitação de assinatura inválida.");
        }
        documentos.cancelarSolicitacaoAssinatura(id, solicitacaoId, ator);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/documents/{id}/sign", consumes = JSON)
    public Assinado assinar(@PathVariable String id, @RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.sign");
        String senha = Validacao.validar(() -> {
            Validacao.uuid(id);
            return Validacao.texto(Validacao.objeto(corpo, "password"), "password").tamanho(1, 128).valor();
        }, "Documento ou credencial inválida.");
        return documentos.assinar(id, senha, agenteUsuario(requisicao), ator);
    }

    @PostMapping(path = "/documents/{id}/cancel", consumes = JSON)
    public ResponseEntity<Void> cancelar(@PathVariable String id, @RequestBody(required = false) JsonNode corpo, HttpServletRequest requisicao) {
        acesso.exigirOrigem(requisicao);
        Ator ator = acesso.exigirAtor(requisicao, "document.cancel");
        String[] dados = Validacao.validar(() -> {
            Validacao.uuid(id);
            JsonNode objeto = Validacao.objeto(corpo, "reason", "password");
            return new String[] { Validacao.texto(objeto, "reason").aparar().tamanho(10, 500).valor(),
                    Validacao.texto(objeto, "password").tamanho(1, 128).valor() };
        }, "Informe o motivo do cancelamento (10 a 500 caracteres) e sua senha.");
        documentos.cancelar(id, dados[0], dados[1], agenteUsuario(requisicao), ator);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- leitura da entrada

    private static DadosRascunho lerRascunho(JsonNode objeto) {
        String tipo = Validacao.texto(objeto, "documentTypeId").uuid().valor();
        String assunto = Validacao.texto(objeto, "subject").aparar().tamanho(3, 300).valor();
        String conteudo = Validacao.texto(objeto, "content").maximo(500_000).transformar(ConteudoDocumento::sanitizar)
                .exigir(ConteudoDocumento::possuiConteudo).valor();
        Instant prazo = null;
        JsonNode prazoInformado = objeto.get("deadline");
        if (prazoInformado != null && !prazoInformado.isNull()) {
            Validacao.exigir(prazoInformado.isTextual());
            try {
                prazo = Tempo.lerIso(prazoInformado.textValue());
            } catch (RuntimeException erro) {
                throw new Validacao.ErroValidacao();
            }
        }
        boolean todos = Validacao.logico(objeto, "sendToAllUnits", false);
        List<String> destinatarios = new ArrayList<>();
        for (JsonNode item : Validacao.lista(objeto, "recipients", 0, 200)) {
            destinatarios.add(Validacao.texto(Validacao.objeto(item, "unitId"), "unitId").uuid().valor());
        }
        Validacao.exigir(todos || !destinatarios.isEmpty());
        return new DadosRascunho(tipo, assunto, conteudo, prazo, todos, destinatarios);
    }

    private static Instant[] periodoRelatorio(Map<String, String> consulta) {
        return Validacao.validar(() -> {
            Validacao.parametros(consulta, "dateFrom", "dateTo");
            String inicio = Validacao.texto(consulta.get("dateFrom")).data().valor();
            String fim = Validacao.texto(consulta.get("dateTo")).data().valor();
            Validacao.exigir(inicio.compareTo(fim) <= 0);
            return new Instant[] { dia(inicio, true), dia(fim, false) };
        }, "Período do relatório inválido.");
    }

    private static Instant dia(String data, boolean inicio) {
        try {
            return inicio ? Tempo.inicioDoDia(data) : Tempo.fimDoDia(data);
        } catch (RuntimeException erro) {
            throw new Validacao.ErroValidacao();
        }
    }

    private static String codigoValidacao(String codigo) {
        return Validacao.validar(() -> Validacao.texto(codigo).aparar().maiusculo().padrao(CODIGO_VALIDACAO).valor(), "Código de validação inválido.");
    }

    private static void exigirUuid(String valor, String mensagem) {
        if (!Validacao.ehUuid(valor)) {
            throw ErroHttp.requisicaoInvalida(mensagem);
        }
    }

    /** 201 com o endereço do recurso criado no cabeçalho Location. */
    private static ResponseEntity<Identificador> criado(Identificador identificador) {
        return ResponseEntity.created(URI.create("/api/v1/documents/" + identificador.id())).body(identificador);
    }

    private static String agenteUsuario(HttpServletRequest requisicao) {
        String agente = requisicao.getHeader("User-Agent");
        return agente == null ? null : agente.substring(0, Math.min(agente.length(), 255));
    }
}
