package br.gov.pmps.comunicacao.autorizacao;

import br.gov.pmps.comunicacao.comum.ErroHttp;
import br.gov.pmps.comunicacao.consentimento.RepositorioConsentimento;

/** Bloqueia o uso do sistema enquanto o usuário não aceitar a versão vigente do termo de consentimento. */
public class VerificadorTermoConsentimento extends VerificadorAcesso {

    private final RepositorioConsentimento consentimento;

    public VerificadorTermoConsentimento(RepositorioConsentimento consentimento) {
        this.consentimento = consentimento;
    }

    @Override
    protected void avaliar(ContextoAcesso contexto) {
        if (consentimento.termoPendente(contexto.getSessao().usuario().id()) != null) {
            throw new ErroHttp(403, "Leia e aceite o termo de consentimento para continuar usando o sistema.", "CONSENT_REQUIRED");
        }
    }
}
