package br.gov.pmps.comunicacao.autorizacao;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.UsuarioSessao;
import br.gov.pmps.comunicacao.autenticacao.RepositorioAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.TipoEventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.comum.Mapas;

/** Administradores só operam o sistema depois de ativar a autenticação em dois fatores. */
public class VerificadorMfaAdministrador extends VerificadorAcesso {

    private final RepositorioAutenticacao autenticacao;

    public VerificadorMfaAdministrador(RepositorioAutenticacao autenticacao) {
        this.autenticacao = autenticacao;
    }

    @Override
    protected void avaliar(ContextoAcesso contexto) {
        UsuarioSessao usuario = contexto.getSessao().usuario();
        if (usuario.tipo() == TipoUsuario.ADMINISTRADOR && !usuario.mfaAtivo()) {
            autenticacao.registrarEvento(EventoAutenticacao.de(usuario.id(), TipoEventoAutenticacao.ACESSO_NEGADO,
                    Mapas.de("reason", "MFA_ENROLLMENT_REQUIRED", "permission", contexto.getPermissao())));
            throw new ErroHttp(403, "Configure a autenticação em dois fatores antes de continuar.", "MFA_ENROLLMENT_REQUIRED");
        }
    }
}
