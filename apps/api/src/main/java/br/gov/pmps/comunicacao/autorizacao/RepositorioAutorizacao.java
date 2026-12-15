package br.gov.pmps.comunicacao.autorizacao;

import java.util.List;

/** Permissões efetivas de um usuário dentro de um setor. */
public interface RepositorioAutorizacao {

    boolean possuiPermissao(String usuarioId, String setorId, String permissao);

    List<String> listarPermissoes(String usuarioId, String setorId);
}
