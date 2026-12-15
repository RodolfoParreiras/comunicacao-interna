package br.gov.pmps.comunicacao.comum;

/** Usuário autenticado e setor ativo responsáveis por uma operação. */
public record Ator(String usuarioId, String setorId) {
}
