package br.gov.pmps.comunicacao.banco;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;
import br.gov.pmps.comunicacao.comum.Textos;

/**
 * Cria uma conta de administrador pela linha de comando, sem nenhuma credencial em variáveis de ambiente.
 * Os dados são digitados por quem opera o servidor; a senha é temporária, gerada aleatoriamente, exibida uma
 * única vez e nunca gravada em arquivo ou log. No primeiro acesso a conta é obrigada a trocar a senha, aceitar o
 * termo de consentimento vigente e cadastrar o MFA (exigido de todo ADMIN). A criação fica na trilha de auditoria.
 * Nunca sobrescreve contas existentes: login ou e-mail repetido encerra o comando sem alterações.
 */
public final class CriacaoAdministrador {

    static final String ACAO_AUDITORIA = "ADMIN_ACCOUNT_BOOTSTRAPPED";
    static final String CONFIRMACAO_ADICIONAL = "CRIAR ADMINISTRADOR";
    private static final Pattern LOGIN = Pattern.compile("^[a-z0-9]+\\.[a-z0-9]+$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String MAIUSCULAS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULAS = "abcdefghijkmnpqrstuvwxyz";
    private static final String DIGITOS = "23456789";
    private static final String SIMBOLOS = "@#$%&*+-=?";
    static final int TAMANHO_SENHA = 20;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    /** Entrada e saída do comando; separadas para permitir testes sem terminal. */
    public interface Terminal {
        String ler(String pergunta);

        void escrever(String texto);
    }

    record Setor(String id, String nome, String secretaria) {
    }

    private CriacaoAdministrador() {
    }

    public static void executar(JdbcClient banco, TransactionTemplate transacao, CodificadorSenha codificador) {
        executar(terminalPadrao(), banco, transacao, codificador);
    }

    static void executar(Terminal terminal, JdbcClient banco, TransactionTemplate transacao, CodificadorSenha codificador) {
        terminal.escrever("""

                Criação de conta de administrador — Comunicação Interna PMPS
                A senha será gerada automaticamente e exibida uma única vez ao final.
                """);
        long administradores = banco.sql("select count(*) from users where type = 'ADMIN' and active and status = 'ACTIVE'")
                .query(Long.class).single();
        if (administradores > 0) {
            terminal.escrever("Atenção: já existe(m) " + administradores + " administrador(es) ativo(s). Prefira criar novas contas pela tela "
                    + "Configurações › Usuários, que registra quem fez a operação.");
            String resposta = terminal.ler("Para continuar mesmo assim, digite " + CONFIRMACAO_ADICIONAL + ": ");
            if (!CONFIRMACAO_ADICIONAL.equals(Textos.aparar(resposta))) {
                throw new IllegalStateException("Operação cancelada.");
            }
        }

        String nome = perguntar(terminal, "Nome completo: ", valor -> valor.length() >= 2 && valor.length() <= 160,
                "Informe um nome com 2 a 160 caracteres.");
        String login = perguntar(terminal, "Login (formato nome.sobrenome): ", true, valor -> LOGIN.matcher(valor).matches() && valor.length() <= 80,
                "Use letras minúsculas e números no formato nome.sobrenome.");
        String email = perguntar(terminal, "E-mail institucional (opcional, Enter para deixar em branco): ", true,
                valor -> valor.isEmpty() || EMAIL.matcher(valor).matches() && valor.length() <= 254, "Informe um e-mail válido.");
        long repetidos = banco.sql("select count(*) from users where lower(login) = :login or (:email <> '' and lower(email) = :email)")
                .param("login", login).param("email", email).query(Long.class).single();
        if (repetidos > 0) {
            throw new IllegalStateException("Já existe uma conta com esse login ou e-mail. Nenhuma alteração foi feita.");
        }

        Destino destino = escolherSetor(terminal, banco);
        terminal.escrever("""

                Resumo
                  Nome:   %s
                  Login:  %s
                  E-mail: %s
                  Setor:  %s
                  Tipo:   Administrador (todas as permissões no setor; MFA obrigatório)
                """.formatted(nome, login, email.isEmpty() ? "(não informado)" : email, destino.descricao()));
        String confirmacao = Textos.aparar(terminal.ler("Confirmar a criação? (s/N): ")).toLowerCase(Locale.ROOT);
        if (!confirmacao.equals("s") && !confirmacao.equals("sim")) {
            throw new IllegalStateException("Operação cancelada.");
        }

        CatalogoRbacSistema.sincronizar(banco, transacao);
        String senha = gerarSenhaTemporaria();
        String hash = codificador.gerarHash(senha);
        transacao.executeWithoutResult(estado -> {
            String setor = destino.setorId() != null ? destino.setorId() : criarSetor(banco, destino);
            String usuario = banco.sql("""
                    insert into users (name, login, email, active, type, status, password_hash, password_reset_required)
                    values (:nome, :login, nullif(:email, ''), true, 'ADMIN', 'ACTIVE', :hash, true)
                    returning id
                    """).param("nome", nome).param("login", login).param("email", email).param("hash", hash).query(String.class).single();
            banco.sql("insert into user_units (user_id, unit_id, is_default, active) values (:usuario::uuid, :setor::uuid, true, true)")
                    .param("usuario", usuario).param("setor", setor).update();
            banco.sql("""
                    insert into user_unit_permissions (user_id, unit_id, permission_id)
                    select :usuario::uuid, :setor::uuid, id from permissions on conflict do nothing
                    """).param("usuario", usuario).param("setor", setor).update();
            banco.sql("""
                    insert into audit_events (actor_user_id, actor_unit_id, action, resource_type, resource_id, metadata)
                    values (:usuario::uuid, :setor::uuid, :acao, 'user', :usuario::uuid, :metadados::jsonb)
                    """).param("usuario", usuario).param("setor", setor).param("acao", ACAO_AUDITORIA)
                    .param("metadados", "{\"origin\":\"command-line\",\"grantedAllPermissions\":true}").update();
        });

        terminal.escrever("""

                Administrador criado.

                  Login:            %s
                  Senha temporária: %s

                Entregue a senha pessoalmente ao titular e não a registre em arquivos, chamados ou mensagens.
                No primeiro acesso o sistema exigirá a troca da senha, o aceite do termo de consentimento
                e o cadastro do MFA. Limpe o histórico deste terminal após anotar a senha.
                """.formatted(login, senha));
    }

    record Destino(String setorId, String nomeSetor, String nomeSecretaria) {
        String descricao() {
            return nomeSetor + " — " + nomeSecretaria + (setorId == null ? " (será criado)" : "");
        }
    }

    private static Destino escolherSetor(Terminal terminal, JdbcClient banco) {
        List<Setor> setores = banco.sql("""
                select u.id, u.name, s.name from units u join secretariats s on s.id = u.secretariat_id
                where u.active and s.active and not u.read_only order by s.name, u.name
                """).query((linha, numero) -> new Setor(linha.getString(1), linha.getString(2), linha.getString(3))).list();
        if (!setores.isEmpty()) {
            terminal.escrever("\nSetores ativos:");
            for (int indice = 0; indice < setores.size(); indice++) {
                Setor setor = setores.get(indice);
                terminal.escrever("  %d) %s — %s".formatted(indice + 1, setor.nome(), setor.secretaria()));
            }
            terminal.escrever("  0) Criar uma nova secretaria e um novo setor");
            while (true) {
                String resposta = Textos.aparar(terminal.ler("Escolha o setor do administrador: "));
                try {
                    int escolha = Integer.parseInt(resposta);
                    if (escolha >= 1 && escolha <= setores.size()) {
                        Setor setor = setores.get(escolha - 1);
                        return new Destino(setor.id(), setor.nome(), setor.secretaria());
                    }
                    if (escolha == 0) {
                        break;
                    }
                } catch (NumberFormatException ignorada) {
                    // Resposta não numérica: pergunta de novo.
                }
                terminal.escrever("Opção inválida.");
            }
        } else {
            terminal.escrever("\nNenhum setor ativo cadastrado: informe a secretaria e o setor que serão criados.");
        }
        String secretaria = perguntar(terminal, "Nome da secretaria: ", valor -> valor.length() >= 2 && valor.length() <= 160,
                "Informe um nome com 2 a 160 caracteres.");
        String setor = perguntar(terminal, "Nome do setor: ", valor -> valor.length() >= 2 && valor.length() <= 160,
                "Informe um nome com 2 a 160 caracteres.");
        return new Destino(null, setor, secretaria);
    }

    private static String criarSetor(JdbcClient banco, Destino destino) {
        String secretaria = banco.sql("""
                insert into secretariats (name) values (:nome)
                on conflict (name) do update set active = true returning id
                """).param("nome", destino.nomeSecretaria()).query(String.class).single();
        return banco.sql("""
                insert into units (secretariat_id, name) values (:secretaria::uuid, :nome)
                on conflict (secretariat_id, name) do update set active = true returning id
                """).param("secretaria", secretaria).param("nome", destino.nomeSetor()).query(String.class).single();
    }

    private static String perguntar(Terminal terminal, String pergunta, Predicate<String> valido, String erro) {
        return perguntar(terminal, pergunta, false, valido, erro);
    }

    /** Pergunta até 5 vezes; com {@code minusculas}, a resposta é normalizada antes da validação. */
    private static String perguntar(Terminal terminal, String pergunta, boolean minusculas, Predicate<String> valido, String erro) {
        for (int tentativa = 0; tentativa < 5; tentativa++) {
            String valor = Textos.aparar(terminal.ler(pergunta));
            if (minusculas) {
                valor = valor.toLowerCase(Locale.ROOT);
            }
            if (valido.test(valor)) {
                return valor;
            }
            terminal.escrever(erro);
        }
        throw new IllegalStateException("Muitas respostas inválidas. Operação cancelada.");
    }

    /** Senha de 20 caracteres com maiúsculas, minúsculas, dígitos e símbolos, sem caracteres ambíguos. */
    static String gerarSenhaTemporaria() {
        String todos = MAIUSCULAS + MINUSCULAS + DIGITOS + SIMBOLOS;
        List<Character> caracteres = new ArrayList<>();
        for (String grupo : List.of(MAIUSCULAS, MINUSCULAS, DIGITOS, SIMBOLOS)) {
            caracteres.add(grupo.charAt(ALEATORIO.nextInt(grupo.length())));
        }
        while (caracteres.size() < TAMANHO_SENHA) {
            caracteres.add(todos.charAt(ALEATORIO.nextInt(todos.length())));
        }
        Collections.shuffle(caracteres, ALEATORIO);
        StringBuilder senha = new StringBuilder(TAMANHO_SENHA);
        caracteres.forEach(senha::append);
        return senha.toString();
    }

    private static Terminal terminalPadrao() {
        Console console = System.console();
        PrintStream saida = System.out;
        BufferedReader entrada = console == null ? new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)) : null;
        return new Terminal() {
            @Override
            public String ler(String pergunta) {
                if (console != null) {
                    String linha = console.readLine("%s", pergunta);
                    if (linha == null) {
                        throw new IllegalStateException("Entrada encerrada. Operação cancelada.");
                    }
                    return linha;
                }
                saida.print(pergunta);
                saida.flush();
                try {
                    String linha = entrada.readLine();
                    if (linha == null) {
                        throw new IllegalStateException("Entrada encerrada. Operação cancelada.");
                    }
                    return linha;
                } catch (IOException erro) {
                    throw new UncheckedIOException(erro);
                }
            }

            @Override
            public void escrever(String texto) {
                saida.println(texto);
                saida.flush();
            }
        };
    }
}
