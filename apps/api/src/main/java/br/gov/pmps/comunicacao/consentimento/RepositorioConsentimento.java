package br.gov.pmps.comunicacao.consentimento;

import java.util.List;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.Aceito;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.TermoConsentimento;
import br.gov.pmps.comunicacao.consentimento.ModelosConsentimento.VersaoTermo;

public interface RepositorioConsentimento {

    /** Versão vigente ainda não aceita pelo usuário, ou null (sem termo publicado ou já aceito). */
    TermoConsentimento termoPendente(String usuarioId);

    List<VersaoTermo> listar();

    VersaoTermo obter(String termoId);

    /** Publica a próxima versão (número sequencial) e audita. */
    VersaoTermo publicar(String titulo, String conteudo, String hashConteudo, Ator ator);

    /** Registra o aceite da versão vigente apenas na auditoria; falha se a versão não for a vigente. Repetir o aceite não duplica. */
    Aceito aceitar(String termoId, Ator ator, String agente);
}
