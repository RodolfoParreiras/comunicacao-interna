package br.gov.pmps.comunicacao.auditoria;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.FiltrosAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.PaginaAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.RelatorioUsuariosSetor;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.ResumoSeguranca;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.SetorRelatorio;
import br.gov.pmps.comunicacao.autorizacao.ControleAcesso;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.comum.Validacao;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1")
public class ControladorAuditoria {

    private static final String PERMISSAO = "audit.read";

    private static final String[] PARAMETROS = { "source", "query", "action", "resourceType", "dateFrom", "dateTo", "page", "pageSize" };

    private final ServicoAuditoria auditoria;
    private final ControleAcesso acesso;

    public ControladorAuditoria(ServicoAuditoria auditoria, ControleAcesso acesso) {
        this.auditoria = auditoria;
        this.acesso = acesso;
    }

    @GetMapping("/audit-events")
    public PaginaAuditoria listar(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        return auditoria.listar(lerFiltros(consulta), ator.setorId());
    }

    @GetMapping("/audit-events/security-summary")
    public ResumoSeguranca resumo(HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        return auditoria.resumo(ator.setorId());
    }

    @GetMapping("/audit-events.csv")
    public ResponseEntity<byte[]> exportar(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        Ator ator = acesso.exigirAtor(requisicao, PERMISSAO);
        ArquivoGerado csv = auditoria.exportarCsv(lerFiltros(consulta), ator.setorId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, csv.tipoMime())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + csv.nome() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(csv.conteudo());
    }

    /** Setores disponíveis para o relatório de usuários (todos, inclusive inativos). */
    @GetMapping("/audit-reports/unit-users/units")
    public List<SetorRelatorio> setoresRelatorio(HttpServletRequest requisicao) {
        acesso.exigirPermissao(requisicao, PERMISSAO);
        return auditoria.setoresDoRelatorio();
    }

    /** Usuários ativos e/ou inativos de qualquer setor, com situação da conta, do vínculo e permissões no setor. */
    @GetMapping("/audit-reports/unit-users")
    public RelatorioUsuariosSetor relatorioUsuarios(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        acesso.exigirPermissao(requisicao, PERMISSAO);
        ConsultaUsuariosSetor dados = lerConsultaUsuarios(consulta);
        return auditoria.relatorioUsuarios(dados.setorId(), dados.situacao());
    }

    @GetMapping("/audit-reports/unit-users.csv")
    public ResponseEntity<byte[]> exportarUsuarios(@RequestParam Map<String, String> consulta, HttpServletRequest requisicao) {
        acesso.exigirPermissao(requisicao, PERMISSAO);
        ConsultaUsuariosSetor dados = lerConsultaUsuarios(consulta);
        ArquivoGerado csv = auditoria.exportarUsuariosCsv(dados.setorId(), dados.situacao());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, csv.tipoMime())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + csv.nome() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(csv.conteudo());
    }

    private record ConsultaUsuariosSetor(String setorId, String situacao) {
    }

    private static ConsultaUsuariosSetor lerConsultaUsuarios(Map<String, String> consulta) {
        return Validacao.validar(() -> {
            Validacao.parametros(consulta, "unitId", "situation");
            String setor = Validacao.texto(consulta.get("unitId")).uuid().valor();
            String situacao = Validacao.texto(consulta.get("situation")).opcional().entre(Set.of("all", "active", "inactive"))
                    .padraoSeAusente("all").valor();
            return new ConsultaUsuariosSetor(setor, situacao);
        }, "Informe um setor e uma situação válidos.");
    }

    private static FiltrosAuditoria lerFiltros(Map<String, String> consulta) {
        return Validacao.validar(() -> {
            Validacao.parametros(consulta, PARAMETROS);
            String fonte = Validacao.texto(consulta.get("source")).opcional().entre(Set.of("administrative", "authentication"))
                    .padraoSeAusente("administrative").valor();
            String busca = Validacao.texto(consulta.get("query")).opcional().aparar().maximo(120).valor();
            String acao = Validacao.texto(consulta.get("action")).opcional().aparar().maximo(100).valor();
            String tipo = Validacao.texto(consulta.get("resourceType")).opcional().aparar().maximo(60).valor();
            String inicio = Validacao.texto(consulta.get("dateFrom")).opcional().data().valor();
            String fim = Validacao.texto(consulta.get("dateTo")).opcional().data().valor();
            int pagina = Validacao.inteiroConsulta(consulta.get("page"), 1, Integer.MAX_VALUE, 1);
            int tamanho = Validacao.inteiroConsulta(consulta.get("pageSize"), 10, 50, 20);
            Validacao.exigir(inicio == null || fim == null || inicio.compareTo(fim) <= 0);
            return new FiltrosAuditoria(fonte, busca, acao, tipo, inicio == null ? null : Tempo.inicioDoDia(inicio),
                    fim == null ? null : Tempo.fimDoDia(fim), pagina, tamanho);
        }, "Filtros de auditoria inválidos.");
    }
}
