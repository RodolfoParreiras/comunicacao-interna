package br.gov.pmps.comunicacao.comum;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;

/**
 * Arquivos enviados (brasão e anexos) ficam no diretório de uploads com nomes aleatórios gerados pelo sistema.
 * Nomes vindos do banco só são aceitos sem separadores de diretório, impedindo travessia de caminho.
 */
public class ArmazenamentoArquivos {

    private final Path raiz;

    public ArmazenamentoArquivos(String diretorio) {
        this.raiz = Path.of(diretorio).toAbsolutePath().normalize();
    }

    public static boolean nomeSimples(String nome) {
        return nome != null && !nome.isEmpty() && !nome.contains("/") && !nome.contains("\\") && !nome.equals(".") && !nome.equals("..");
    }

    /** Grava um arquivo novo (falha se já existir) com permissão restrita ao dono do processo. */
    public Path gravarNovo(String subdiretorio, String nome, byte[] conteudo) {
        try {
            Path diretorio = subdiretorio == null ? raiz : raiz.resolve(subdiretorio);
            Files.createDirectories(diretorio);
            Path arquivo = diretorio.resolve(nome);
            Files.write(arquivo, conteudo, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(arquivo, PosixFilePermissions.fromString("rw-------"));
            }
            return arquivo;
        } catch (IOException erro) {
            throw new UncheckedIOException("Não foi possível gravar o arquivo enviado.", erro);
        }
    }

    public void removerSilenciosamente(Path arquivo) {
        try {
            Files.deleteIfExists(arquivo);
        } catch (IOException erro) {
            // A limpeza de um arquivo não registrado não deve mascarar a falha original.
        }
    }

    /** Lê um arquivo armazenado; devolve null quando o nome é inválido ou o arquivo não existe. */
    public byte[] ler(String subdiretorio, String nome) {
        if (!nomeSimples(nome)) {
            return null;
        }
        Path arquivo = (subdiretorio == null ? raiz : raiz.resolve(subdiretorio)).resolve(nome);
        try {
            return Files.readAllBytes(arquivo);
        } catch (IOException erro) {
            return null;
        }
    }
}
