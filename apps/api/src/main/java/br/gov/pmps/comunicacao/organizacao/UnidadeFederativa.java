package br.gov.pmps.comunicacao.organizacao;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** As 27 unidades federativas: sigla escolhida em Configurações › Geral e o nome impresso no cabeçalho dos documentos. */
public final class UnidadeFederativa {

    private static final Map<String, String> NOMES = new LinkedHashMap<>();

    static {
        NOMES.put("AC", "Estado do Acre");
        NOMES.put("AL", "Estado de Alagoas");
        NOMES.put("AP", "Estado do Amapá");
        NOMES.put("AM", "Estado do Amazonas");
        NOMES.put("BA", "Estado da Bahia");
        NOMES.put("CE", "Estado do Ceará");
        NOMES.put("DF", "Distrito Federal");
        NOMES.put("ES", "Estado do Espírito Santo");
        NOMES.put("GO", "Estado de Goiás");
        NOMES.put("MA", "Estado do Maranhão");
        NOMES.put("MT", "Estado de Mato Grosso");
        NOMES.put("MS", "Estado de Mato Grosso do Sul");
        NOMES.put("MG", "Estado de Minas Gerais");
        NOMES.put("PA", "Estado do Pará");
        NOMES.put("PB", "Estado da Paraíba");
        NOMES.put("PR", "Estado do Paraná");
        NOMES.put("PE", "Estado de Pernambuco");
        NOMES.put("PI", "Estado do Piauí");
        NOMES.put("RJ", "Estado do Rio de Janeiro");
        NOMES.put("RN", "Estado do Rio Grande do Norte");
        NOMES.put("RS", "Estado do Rio Grande do Sul");
        NOMES.put("RO", "Estado de Rondônia");
        NOMES.put("RR", "Estado de Roraima");
        NOMES.put("SC", "Estado de Santa Catarina");
        NOMES.put("SP", "Estado de São Paulo");
        NOMES.put("SE", "Estado de Sergipe");
        NOMES.put("TO", "Estado do Tocantins");
    }

    private UnidadeFederativa() {
    }

    public static Set<String> siglas() {
        return NOMES.keySet();
    }

    /** Nome do Estado para o cabeçalho (ex.: RJ → "Estado do Rio de Janeiro"); null para sigla desconhecida. */
    public static String nomeEstado(String sigla) {
        return sigla == null ? null : NOMES.get(sigla);
    }
}
