package br.gov.pmps.comunicacao.documento;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RetratoEmissao;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.SetorRetratado;

/**
 * Builder do retrato institucional congelado no envio. Reúne instituição, tipo, origem, elaborador,
 * destinatários, setores dos assinantes e rodapé (endereço e telefone), mantendo o documento oficial idêntico mesmo após mudanças de cadastro.
 */
public class RetratoEmissaoBuilder {

    private InstituicaoDocumento instituicao = InstituicaoDocumento.padrao();
    private String nomeTipo;
    private String nomeSetorOrigem;
    private String nomeSecretariaOrigem;
    private String nomeElaborador;
    private String cargoElaborador;
    private final List<SetorRetratado> destinatarios = new ArrayList<>();
    private final Map<String, String> setoresAssinantes = new LinkedHashMap<>();
    private RodapeDocumento rodape;

    public RetratoEmissaoBuilder instituicao(InstituicaoDocumento instituicao) {
        this.instituicao = instituicao;
        return this;
    }

    public RetratoEmissaoBuilder tipo(String nomeTipo) {
        this.nomeTipo = nomeTipo;
        return this;
    }

    public RetratoEmissaoBuilder origem(String nomeSetor, String nomeSecretaria) {
        this.nomeSetorOrigem = nomeSetor;
        this.nomeSecretariaOrigem = nomeSecretaria;
        return this;
    }

    public RetratoEmissaoBuilder elaborador(String nome, String cargo) {
        this.nomeElaborador = nome;
        this.cargoElaborador = cargo;
        return this;
    }

    public RetratoEmissaoBuilder destinatario(String setorId, String nomeSetor, String nomeSecretaria) {
        destinatarios.add(new SetorRetratado(setorId, nomeSetor, nomeSecretaria));
        return this;
    }

    public RetratoEmissaoBuilder assinante(String codigoValidacao, String nomeSetor) {
        setoresAssinantes.put(codigoValidacao, nomeSetor);
        return this;
    }

    public RetratoEmissaoBuilder rodape(RodapeDocumento rodape) {
        this.rodape = rodape;
        return this;
    }

    public RetratoEmissao build() {
        if (nomeTipo == null || nomeSetorOrigem == null || nomeSecretariaOrigem == null || nomeElaborador == null) {
            throw new IllegalStateException("Retrato de emissão incompleto.");
        }
        return new RetratoEmissao(2, instituicao, nomeTipo, nomeSetorOrigem, nomeSecretariaOrigem, nomeElaborador, cargoElaborador,
                List.copyOf(destinatarios), Map.copyOf(setoresAssinantes), rodape);
    }
}
