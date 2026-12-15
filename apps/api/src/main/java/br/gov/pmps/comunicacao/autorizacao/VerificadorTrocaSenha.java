package br.gov.pmps.comunicacao.autorizacao;

import br.gov.pmps.comunicacao.comum.ErroHttp;

/** Bloqueia o uso do sistema enquanto a conta precisar definir uma nova senha. */
public class VerificadorTrocaSenha extends VerificadorAcesso {

    @Override
    protected void avaliar(ContextoAcesso contexto) {
        if (contexto.getSessao().usuario().trocaSenhaObrigatoria()) {
            throw ErroHttp.proibido("Defina uma nova senha antes de continuar.");
        }
    }
}
