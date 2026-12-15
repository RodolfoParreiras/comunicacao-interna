package br.gov.pmps.comunicacao.autenticacao;

/** Geração e verificação de hashes de senha. */
public interface CodificadorSenha {

    String gerarHash(String senha);

    /** Verifica a senha; com hash ausente, executa verificação equivalente para não revelar contas inexistentes pelo tempo de resposta. */
    boolean verificar(String hash, String senha);
}
