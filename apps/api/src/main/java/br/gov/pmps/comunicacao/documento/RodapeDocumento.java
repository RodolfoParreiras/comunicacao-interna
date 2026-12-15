package br.gov.pmps.comunicacao.documento;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import br.gov.pmps.comunicacao.comum.Textos;

/**
 * Rodapé do documento oficial: localização e telefone da secretaria de origem. Sem endereço cadastrado na secretaria,
 * usa o endereço da prefeitura; sem telefone, o telefone da prefeitura. Congelado no retrato de emissão.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RodapeDocumento(@JsonProperty("address") String endereco, @JsonProperty("phone") String telefone) {

    /** Endereço postal; cidade e UF vêm sempre da prefeitura. */
    public record Endereco(String logradouro, String numero, String complemento, String bairro, String cep) {

        boolean definido() {
            return preenchido(logradouro);
        }
    }

    public static RodapeDocumento compor(Endereco secretaria, String telefoneSecretaria, Endereco prefeitura, String telefonePrefeitura,
            String cidade, String uf) {
        Endereco endereco = secretaria != null && secretaria.definido() ? secretaria : prefeitura;
        String textoEndereco = endereco != null && endereco.definido() ? formatar(endereco, cidade, uf) : null;
        String telefone = preenchido(telefoneSecretaria) ? Textos.aparar(telefoneSecretaria)
                : preenchido(telefonePrefeitura) ? Textos.aparar(telefonePrefeitura) : null;
        return new RodapeDocumento(textoEndereco, telefone);
    }

    /** Ex.: "Rua Direita, 100, Sala 2 - Centro - Paraíba do Sul/RJ - CEP 25850-000". */
    static String formatar(Endereco endereco, String cidade, String uf) {
        List<String> partes = new ArrayList<>();
        String primeira = Textos.aparar(endereco.logradouro()) + (preenchido(endereco.numero()) ? ", " + Textos.aparar(endereco.numero()) : "")
                + (preenchido(endereco.complemento()) ? ", " + Textos.aparar(endereco.complemento()) : "");
        partes.add(primeira);
        if (preenchido(endereco.bairro())) {
            partes.add(Textos.aparar(endereco.bairro()));
        }
        if (preenchido(cidade)) {
            partes.add(Textos.aparar(cidade) + (preenchido(uf) ? "/" + Textos.aparar(uf) : ""));
        }
        if (preenchido(endereco.cep())) {
            String cep = endereco.cep().replaceAll("\\D", "");
            partes.add("CEP " + (cep.length() == 8 ? cep.substring(0, 5) + "-" + cep.substring(5) : Textos.aparar(endereco.cep())));
        }
        return String.join(" - ", partes);
    }

    public boolean vazio() {
        return endereco == null && telefone == null;
    }

    private static boolean preenchido(String valor) {
        return valor != null && !Textos.aparar(valor).isEmpty();
    }
}
