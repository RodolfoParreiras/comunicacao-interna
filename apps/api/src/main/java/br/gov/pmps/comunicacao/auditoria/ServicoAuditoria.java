package br.gov.pmps.comunicacao.auditoria;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.FiltrosAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.PaginaAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.RelatorioUsuariosSetor;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.ResumoSeguranca;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.SetorRelatorio;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.TotaisUsuariosSetor;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.UsuarioSetor;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.Tempo;

/**
 * Consulta e exportação das trilhas de auditoria (restritas ao setor ativo do ator) e do relatório de usuários por setor,
 * que pode ser emitido para qualquer setor por quem tem a permissão de auditoria.
 */
public class ServicoAuditoria {

    /** Limite de linhas da exportação, para que um único pedido não varra toda a trilha. */
    static final int LIMITE_EXPORTACAO = 5_000;

    private final RepositorioAuditoria repositorio;

    public ServicoAuditoria(RepositorioAuditoria repositorio) {
        this.repositorio = repositorio;
    }

    public PaginaAuditoria listar(FiltrosAuditoria filtros, String setorId) {
        return repositorio.listar(filtros, setorId);
    }

    public ResumoSeguranca resumo(String setorId) {
        return repositorio.resumoSeguranca(setorId);
    }

    public ArquivoGerado exportarCsv(FiltrosAuditoria filtros, String setorId) {
        String csv = new AuditoriaCsv(repositorio.listar(filtros.comPaginacao(1, LIMITE_EXPORTACAO), setorId).itens()).gerar();
        return new ArquivoGerado("AUDITORIA.csv", "text/csv; charset=utf-8", csv.getBytes(StandardCharsets.UTF_8));
    }

    public List<SetorRelatorio> setoresDoRelatorio() {
        return repositorio.listarSetores();
    }

    /** Usuários com vínculo (ativo ou inativo) no setor; situação: all, active ou inactive. */
    public RelatorioUsuariosSetor relatorioUsuarios(String setorId, String situacao) {
        SetorRelatorio setor = repositorio.buscarSetor(setorId);
        if (setor == null) {
            throw FalhaNegocio.naoEncontrado("Setor não encontrado.");
        }
        List<UsuarioSetor> todos = repositorio.listarUsuariosDoSetor(setorId);
        long ativos = todos.stream().filter(usuario -> "ACTIVE".equals(usuario.situacao())).count();
        List<UsuarioSetor> itens = switch (situacao) {
            case "active" -> todos.stream().filter(usuario -> "ACTIVE".equals(usuario.situacao())).toList();
            case "inactive" -> todos.stream().filter(usuario -> "INACTIVE".equals(usuario.situacao())).toList();
            default -> todos;
        };
        return new RelatorioUsuariosSetor(setor, situacao, Tempo.agora(), new TotaisUsuariosSetor(todos.size(), ativos, todos.size() - ativos), itens);
    }

    public ArquivoGerado exportarUsuariosCsv(String setorId, String situacao) {
        RelatorioUsuariosSetor relatorio = relatorioUsuarios(setorId, situacao);
        String csv = new UsuariosSetorCsv(relatorio).gerar();
        String sigla = relatorio.setor().sigla() != null && !relatorio.setor().sigla().isBlank() ? relatorio.setor().sigla() : relatorio.setor().nome();
        String nome = Normalizer.normalize(sigla, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]+", "-")
                .replaceAll("(^-|-$)", "").toUpperCase(java.util.Locale.ROOT);
        return new ArquivoGerado("USUARIOS-" + (nome.isEmpty() ? "SETOR" : nome) + ".csv", "text/csv; charset=utf-8", csv.getBytes(StandardCharsets.UTF_8));
    }
}
