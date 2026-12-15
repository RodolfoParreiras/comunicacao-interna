package br.gov.pmps.comunicacao.comum;

/** Conteúdo binário produzido por um serviço (PDF, CSV, imagem); a camada web define os cabeçalhos da resposta. */
public record ArquivoGerado(String nome, String tipoMime, byte[] conteudo) {
}
