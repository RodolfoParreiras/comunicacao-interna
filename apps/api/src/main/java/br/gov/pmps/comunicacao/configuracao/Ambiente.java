package br.gov.pmps.comunicacao.configuracao;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Configuração lida exclusivamente das variáveis de ambiente, com padrões apenas para desenvolvimento.
 * Em produção, recusa segredos de exemplo e senha fraca do banco, impedindo a inicialização insegura.
 */
public record Ambiente(
        String nodeEnv,
        String apiHost,
        int apiPort,
        boolean trustProxy,
        int globalRateLimitMax,
        String databaseUrl,
        String webOrigin,
        String sessionCookieName,
        int sessionTtlHours,
        boolean cookieSecure,
        String uploadDir,
        String initialUserPassword,
        String documentSigningSecret,
        String mfaEncryptionSecret) {

    private static final Pattern SEGREDO_DE_EXEMPLO = Pattern.compile("^(development-only-|troque-).*", Pattern.CASE_INSENSITIVE);

    public boolean producao() {
        return "production".equals(nodeEnv);
    }

    public boolean teste() {
        return "test".equals(nodeEnv);
    }

    public static Ambiente carregar(Map<String, String> fonte) {
        Leitor leitor = new Leitor(fonte);
        Ambiente ambiente = new Ambiente(
                leitor.opcao("NODE_ENV", Set.of("development", "test", "production"), "development"),
                leitor.texto("API_HOST", "0.0.0.0", 0, Integer.MAX_VALUE),
                leitor.inteiro("API_PORT", 3333, 1, Integer.MAX_VALUE),
                leitor.logico("TRUST_PROXY", false),
                leitor.inteiro("GLOBAL_RATE_LIMIT_MAX", 300, 30, 10_000),
                leitor.url("DATABASE_URL", "postgresql://pmps:pmps@localhost:5432/comunicacao_interna"),
                leitor.url("WEB_ORIGIN", "http://localhost:5173"),
                leitor.texto("SESSION_COOKIE_NAME", "pmps_session", 1, Integer.MAX_VALUE),
                leitor.inteiro("SESSION_TTL_HOURS", 12, 1, 168),
                leitor.logico("COOKIE_SECURE", false),
                leitor.texto("UPLOAD_DIR", "./data/uploads", 1, Integer.MAX_VALUE),
                leitor.texto("INITIAL_USER_PASSWORD", "Mudar@123!", 10, 128),
                leitor.texto("DOCUMENT_SIGNING_SECRET", "development-only-change-this-signing-secret", 32, 512),
                leitor.texto("MFA_ENCRYPTION_SECRET", "development-only-change-this-mfa-secret", 32, 512));
        if (!leitor.erros.isEmpty()) {
            throw new IllegalStateException("Configuração de ambiente inválida: " + String.join("; ", leitor.erros));
        }
        List<String> erros = new ArrayList<>();
        if (ambiente.producao()) {
            // Em produção, valores padrão do código ou de exemplo do .env.example não podem proteger assinaturas, MFA ou o banco.
            if (SEGREDO_DE_EXEMPLO.matcher(ambiente.documentSigningSecret()).matches()) {
                erros.add("DOCUMENT_SIGNING_SECRET: Defina DOCUMENT_SIGNING_SECRET com um valor aleatório exclusivo.");
            }
            if (SEGREDO_DE_EXEMPLO.matcher(ambiente.mfaEncryptionSecret()).matches()) {
                erros.add("MFA_ENCRYPTION_SECRET: Defina MFA_ENCRYPTION_SECRET com um valor aleatório exclusivo.");
            }
            String senhaBanco = senhaDoBanco(ambiente.databaseUrl());
            if (senhaBanco.length() < 16 || SEGREDO_DE_EXEMPLO.matcher(senhaBanco).matches()) {
                erros.add("DATABASE_URL: Use uma senha do banco exclusiva com pelo menos 16 caracteres.");
            }
        }
        if (!erros.isEmpty()) {
            throw new IllegalStateException("Configuração de ambiente inválida: " + String.join("; ", erros));
        }
        return ambiente;
    }

    private static String senhaDoBanco(String url) {
        try {
            String usuario = new URI(url).getRawUserInfo();
            if (usuario == null || !usuario.contains(":")) {
                return "";
            }
            return URLDecoder.decode(usuario.substring(usuario.indexOf(':') + 1).replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (Exception erro) {
            return "";
        }
    }

    private static final class Leitor {
        private final Map<String, String> fonte;
        private final List<String> erros = new ArrayList<>();

        private Leitor(Map<String, String> fonte) {
            this.fonte = fonte;
        }

        private String texto(String nome, String padrao, int minimo, int maximo) {
            String valor = fonte.get(nome);
            if (valor == null) {
                return padrao;
            }
            if (valor.length() < minimo || valor.length() > maximo) {
                erros.add(nome + ": tamanho inválido.");
            }
            return valor;
        }

        private String opcao(String nome, Set<String> permitidas, String padrao) {
            String valor = fonte.getOrDefault(nome, padrao);
            if (!permitidas.contains(valor)) {
                erros.add(nome + ": valor não permitido.");
            }
            return valor;
        }

        private boolean logico(String nome, boolean padrao) {
            String valor = fonte.get(nome);
            if (valor == null) {
                return padrao;
            }
            if (!valor.equals("true") && !valor.equals("false")) {
                erros.add(nome + ": use true ou false.");
            }
            return valor.equals("true");
        }

        private int inteiro(String nome, int padrao, int minimo, int maximo) {
            String valor = fonte.get(nome);
            if (valor == null) {
                return padrao;
            }
            try {
                double numero = valor.isBlank() ? 0 : Double.parseDouble(valor.trim());
                if (numero != Math.rint(numero) || numero < minimo || numero > maximo) {
                    erros.add(nome + ": número fora do intervalo permitido.");
                    return padrao;
                }
                return (int) numero;
            } catch (NumberFormatException erro) {
                erros.add(nome + ": número inválido.");
                return padrao;
            }
        }

        private String url(String nome, String padrao) {
            String valor = fonte.getOrDefault(nome, padrao);
            try {
                URI uri = new URI(valor);
                if (uri.getScheme() == null) {
                    erros.add(nome + ": URL inválida.");
                }
            } catch (Exception erro) {
                erros.add(nome + ": URL inválida.");
            }
            return valor;
        }
    }
}
