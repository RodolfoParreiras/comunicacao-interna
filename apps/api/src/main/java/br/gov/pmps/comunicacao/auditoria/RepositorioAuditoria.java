package br.gov.pmps.comunicacao.auditoria;

import java.util.List;

import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.FiltrosAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.PaginaAuditoria;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.ResumoSeguranca;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.SetorRelatorio;
import br.gov.pmps.comunicacao.auditoria.ModelosAuditoria.UsuarioSetor;

/** Consulta das trilhas administrativa e de autenticação, sempre limitadas ao setor ativo. */
public interface RepositorioAuditoria {

    PaginaAuditoria listar(FiltrosAuditoria filtros, String setorId);

    ResumoSeguranca resumoSeguranca(String setorId);

    /** Todos os setores (ativos e inativos), para escolha no relatório de usuários. */
    List<SetorRelatorio> listarSetores();

    SetorRelatorio buscarSetor(String setorId);

    /** Todos os usuários que possuem ou já possuíram vínculo com o setor. */
    List<UsuarioSetor> listarUsuariosDoSetor(String setorId);
}
