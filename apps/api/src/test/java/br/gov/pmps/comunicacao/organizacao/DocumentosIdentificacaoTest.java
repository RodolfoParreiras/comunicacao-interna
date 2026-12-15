package br.gov.pmps.comunicacao.organizacao;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DocumentosIdentificacaoTest {

    @Test
    void normalizaEValidaOsDigitosVerificadoresDoCpf() {
        assertThat(Cpf.normalizar("529.982.247-25")).isEqualTo("52998224725");
        assertThat(Cpf.valido("529.982.247-25")).isTrue();
    }

    @Test
    void rejeitaCpfInvalidoOuComDigitosRepetidos() {
        assertThat(Cpf.valido("529.982.247-24")).isFalse();
        assertThat(Cpf.valido("111.111.111-11")).isFalse();
    }

    @Test
    void normalizaEValidaOsDigitosVerificadoresDoCnpj() {
        assertThat(Cnpj.normalizar("11.222.333/0001-81")).isEqualTo("11222333000181");
        assertThat(Cnpj.valido("11.222.333/0001-81")).isTrue();
    }

    @Test
    void rejeitaCnpjInvalido() {
        assertThat(Cnpj.valido("11.222.333/0001-80")).isFalse();
        assertThat(Cnpj.valido("11.111.111/1111-11")).isFalse();
    }
}
