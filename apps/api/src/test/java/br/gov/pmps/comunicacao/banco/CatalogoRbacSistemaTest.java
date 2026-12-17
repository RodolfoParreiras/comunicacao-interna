package br.gov.pmps.comunicacao.banco;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema.PermissaoSistema;

class CatalogoRbacSistemaTest {

    @Test
    void concedeAutomaticamenteSomenteAsFuncoesBasicasDeComunicacao() {
        assertThat(CatalogoRbacSistema.basicas())
                .containsExactly("document.read", "document.create", "document.respond", "document.sign", "document.send");
    }

    @Test
    void mantemGestaoRelatoriosEAuditoriaForaDasPermissoesBasicas() {
        assertThat(CatalogoRbacSistema.basicas()).doesNotContain("reports.unit", "audit.read", "users.manage", "permissions.manage",
                "institution.manage", "document_types.manage");
    }

    @Test
    void defineUmaPermissaoPorFuncionalidadeSemPerfisOuPermissoesAmplas() {
        List<String> codigos = CatalogoRbacSistema.codigos();
        assertThat(new HashSet<>(codigos)).hasSameSizeAs(codigos);
        assertThat(codigos).hasSize(16).contains("document.cancel").doesNotContain("organization.manage", "access.manage", "system.configure",
                "attachment.manage", "reports.authorized");
        assertThat(CatalogoRbacSistema.CONFIGURACOES).allSatisfy(codigo -> assertThat(codigos).contains(codigo));
    }

    @Test
    void marcaComoAdministrativasAsPermissoesDeConfiguracaoEAuditoria() {
        assertThat(CatalogoRbacSistema.PERMISSOES.stream().filter(PermissaoSistema::administrativa).map(PermissaoSistema::codigo))
                .containsExactlyInAnyOrder("audit.read", "institution.manage", "secretariats.manage", "units.manage", "users.manage",
                        "memberships.manage", "permissions.manage", "document_types.manage", "consent_terms.manage");
        assertThat(CatalogoRbacSistema.PERMISSOES).noneMatch(permissao -> permissao.basica() && permissao.administrativa());
    }
}
