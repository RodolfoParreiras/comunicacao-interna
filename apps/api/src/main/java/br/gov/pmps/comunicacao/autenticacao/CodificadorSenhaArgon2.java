package br.gov.pmps.comunicacao.autenticacao;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/**
 * Adapter do Argon2PasswordEncoder para a interface {@link CodificadorSenha}. Usa Argon2id com
 * 19 MiB, 2 iterações e paralelismo 1, gerando hashes no formato PHC já gravados no banco
 * ({@code $argon2id$v=19$m=19456,t=2,p=1$...}).
 */
public class CodificadorSenhaArgon2 implements CodificadorSenha {

    private final Argon2PasswordEncoder codificador = new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
    private volatile String hashFicticio;

    @Override
    public String gerarHash(String senha) {
        return codificador.encode(senha);
    }

    @Override
    public boolean verificar(String hash, String senha) {
        String alvo = hash != null ? hash : hashFicticio();
        try {
            return codificador.matches(senha, alvo) && hash != null;
        } catch (RuntimeException erro) {
            return false;
        }
    }

    private String hashFicticio() {
        if (hashFicticio == null) {
            hashFicticio = codificador.encode("invalid-account-password");
        }
        return hashFicticio;
    }
}
