package br.gov.pmps.comunicacao.banco;

import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;

/**
 * Dados sintéticos de homologação: uma secretaria, um setor e um administrador. Recusa executar fora de
 * NODE_ENV=development. Nenhuma credencial vem do ambiente: a cada execução o administrador de homologação recebe uma
 * senha temporária aleatória, exibida uma única vez, que deve ser trocada no primeiro acesso.
 */
public final class SementeDesenvolvimento {

    private SementeDesenvolvimento() {
    }

    public static void executar(Map<String, String> variaveis, JdbcClient banco, TransactionTemplate transacao, CodificadorSenha codificador) {
        if (!"development".equals(variaveis.get("NODE_ENV"))) {
            throw new IllegalStateException("A semente de desenvolvimento só pode ser executada com NODE_ENV=development.");
        }
        String senha = CriacaoAdministrador.gerarSenhaTemporaria();
        String email = "admin.teste@localhost.invalid";
        String nome = "Administrador de Homologação";
        CatalogoRbacSistema.sincronizar(banco, transacao);
        String hash = codificador.gerarHash(senha);
        transacao.executeWithoutResult(estado -> {
            String secretaria = banco.sql("""
                    insert into secretariats (name) values ('Secretaria de Testes')
                    on conflict (name) do update set active = true returning id
                    """).query(String.class).single();
            String setor = banco.sql("""
                    insert into units (secretariat_id, name, acronym) values (:secretaria::uuid, 'Setor de Homologação', 'HML')
                    on conflict (secretariat_id, name) do update set active = true, acronym = 'HML' returning id
                    """).param("secretaria", secretaria).query(String.class).single();
            String usuario = banco.sql("""
                    insert into users (name, login, email, active, type, status, password_hash, password_reset_required)
                    values (:nome, 'administrador.homologacao', :email, true, 'ADMIN', 'ACTIVE', :hash, true)
                    on conflict (email) do update set name = excluded.name, login = excluded.login, active = true, type = 'ADMIN', status = 'ACTIVE',
                        password_hash = excluded.password_hash, password_reset_required = true
                    returning id
                    """).param("nome", nome).param("email", email).param("hash", hash).query(String.class).single();
            banco.sql("""
                    insert into user_units (user_id, unit_id, is_default, active) values (:usuario::uuid, :setor::uuid, true, true)
                    on conflict (user_id, unit_id) do update set is_default = true, active = true
                    """).param("usuario", usuario).param("setor", setor).update();
            // O administrador de homologação recebe todas as permissões do catálogo no setor de testes.
            banco.sql("""
                    insert into user_unit_permissions (user_id, unit_id, permission_id)
                    select :usuario::uuid, :setor::uuid, id from permissions on conflict do nothing
                    """).param("usuario", usuario).param("setor", setor).update();
        });
        System.out.println("Dados sintéticos preparados. Login: administrador.homologacao | Senha temporária: " + senha);
        System.out.println("A senha é exibida somente agora e deverá ser trocada no primeiro acesso.");
    }
}
