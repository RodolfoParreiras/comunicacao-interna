package br.gov.pmps.comunicacao.auditoria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.RelatorioUsuariosSetor;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.UsuarioSetor;
import br.gov.pmps.comunicacao.comum.ExportadorCsv;
import br.gov.pmps.comunicacao.comum.Tempo;

/** Exportação em CSV do relatório de usuários de um setor (sem CPF). */
public class UsuariosSetorCsv extends ExportadorCsv {

    private final RelatorioUsuariosSetor relatorio;

    public UsuariosSetorCsv(RelatorioUsuariosSetor relatorio) {
        this.relatorio = relatorio;
    }

    @Override
    protected List<List<Object>> linhas() {
        List<List<Object>> linhas = new ArrayList<>();
        linhas.add(List.of("Relatório de usuários do setor"));
        linhas.add(List.of("Setor", relatorio.setor().secretaria() + " / " + relatorio.setor().nome()));
        linhas.add(List.of("Situação consultada", rotuloFiltro(relatorio.situacao())));
        linhas.add(List.of("Gerado em", Tempo.dataHora(relatorio.geradoEm())));
        linhas.add(List.of("Total", relatorio.totais().total(), "Ativos", relatorio.totais().ativos(), "Inativos", relatorio.totais().inativos()));
        linhas.add(List.of());
        linhas.add(List.of("Nome", "Login", "Cargo", "Tipo de conta", "Situação no setor", "Motivo da inatividade", "Situação da conta",
                "Vínculo", "Setor padrão", "Verificação em duas etapas", "Vinculado em", "Situação do vínculo alterada em",
                "Alterada por", "Último acesso", "Permissões no setor"));
        for (UsuarioSetor usuario : relatorio.itens()) {
            linhas.add(Arrays.asList(usuario.nome(), usuario.login(), usuario.cargo(), "ADMIN".equals(usuario.tipoConta()) ? "Administrador" : "Usuário",
                    "ACTIVE".equals(usuario.situacao()) ? "Ativo" : "Inativo", usuario.motivoInatividade(), rotuloConta(usuario),
                    usuario.vinculoAtivo() ? "Ativo" : "Inativo", usuario.padrao() ? "Sim" : "Não", usuario.mfaAtivo() ? "Ativa" : "Não ativa",
                    dataHora(usuario.vinculadoEm()), dataHora(usuario.situacaoAlteradaEm()), usuario.situacaoAlteradaPor(),
                    dataHora(usuario.ultimoAcesso()), String.join(", ", usuario.permissoes())));
        }
        return linhas;
    }

    private static String dataHora(java.time.Instant instante) {
        return instante == null ? null : Tempo.dataHora(instante);
    }

    private static String rotuloFiltro(String situacao) {
        return switch (situacao) {
            case "active" -> "Somente ativos";
            case "inactive" -> "Somente inativos";
            default -> "Ativos e inativos";
        };
    }

    private static String rotuloConta(UsuarioSetor usuario) {
        if (!usuario.contaAtiva()) {
            return "Inativa";
        }
        return switch (usuario.situacaoConta()) {
            case "ACTIVE" -> "Ativa";
            case "BLOCKED" -> "Bloqueada";
            case "PENDING" -> "Pendente";
            default -> "Inativa";
        };
    }
}
