package br.gov.pmps.comunicacao.autorizacao;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Permissões concedidas diretamente ao vínculo ativo do usuário no setor (sem perfis ou herança). */
public class RepositorioAutorizacaoJdbc implements RepositorioAutorizacao {

    private final JdbcClient banco;

    public RepositorioAutorizacaoJdbc(JdbcClient banco) {
        this.banco = banco;
    }

    @Override
    public List<String> listarPermissoes(String usuarioId, String setorId) {
        List<String> concedidas = banco.sql("""
                select p.code
                from user_unit_permissions uup
                inner join user_units uu on uu.user_id = uup.user_id and uu.unit_id = uup.unit_id
                inner join units u on u.id = uu.unit_id
                inner join secretariats s on s.id = u.secretariat_id
                inner join permissions p on p.id = uup.permission_id
                where uup.user_id = :usuario::uuid and uup.unit_id = :setor::uuid
                  and uu.active and u.active and s.active
                order by p.code
                """)
                .param("usuario", usuarioId)
                .param("setor", setorId)
                .query(String.class)
                .list();
        boolean apenasLeitura = banco.sql("select read_only from units where id = :setor::uuid")
                .param("setor", setorId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
        return ResolucaoPermissoes.aplicarModoSetor(concedidas, apenasLeitura);
    }

    @Override
    public boolean possuiPermissao(String usuarioId, String setorId, String permissao) {
        return listarPermissoes(usuarioId, setorId).contains(permissao);
    }
}
