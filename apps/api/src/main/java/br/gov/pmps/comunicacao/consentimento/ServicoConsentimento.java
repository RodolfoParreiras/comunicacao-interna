package br.gov.pmps.comunicacao.consentimento;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.Aceito;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.ListaTermos;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.TermoConsentimento;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.VersaoTermo;

/**
 * Termo de consentimento para uso do sistema: publicação de versões (imutáveis); os aceites são registrados apenas na auditoria.
 * Enquanto houver versão vigente não aceita, o usuário não acessa as funcionalidades protegidas.
 */
public class ServicoConsentimento {

    private final RepositorioConsentimento repositorio;

    public ServicoConsentimento(RepositorioConsentimento repositorio) {
        this.repositorio = repositorio;
    }

    public TermoConsentimento termoPendente(String usuarioId) {
        return repositorio.termoPendente(usuarioId);
    }

    public ListaTermos listar() {
        return new ListaTermos(repositorio.listar());
    }

    public VersaoTermo publicar(String titulo, String conteudo, Ator ator) {
        return repositorio.publicar(titulo, conteudo, hash(titulo, conteudo), ator);
    }

    public Aceito aceitar(String termoId, Ator ator, String agente) {
        return repositorio.aceitar(termoId, ator, agente);
    }

    /** SHA-256 do título e do conteúdo publicados: prova de qual texto foi aceito. */
    static String hash(String titulo, String conteudo) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((titulo + "\n\n" + conteudo).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException erro) {
            throw new IllegalStateException(erro);
        }
    }
}
