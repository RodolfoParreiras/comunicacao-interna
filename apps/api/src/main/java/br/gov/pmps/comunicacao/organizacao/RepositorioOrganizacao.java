package br.gov.pmps.comunicacao.organizacao;

import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Criado;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSecretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSetor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosUsuario;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.EstruturaOrganizacional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Instituicao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.MarcaInstitucional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PoliticaRetencao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.UsuarioCriado;

/** Estrutura organizacional, contas, vínculos, perfis e configurações institucionais. Toda mutação é auditada. */
public interface RepositorioOrganizacao {

    EstruturaOrganizacional listar();

    MarcaInstitucional obterMarca();

    void atualizarInstituicao(Instituicao dados, Ator ator);

    void atualizarBrasao(String nomeArquivo, String tipoMime, Ator ator);

    void atualizarPoliticaRetencao(PoliticaRetencao dados, Ator ator);

    Criado criarSecretaria(DadosSecretaria dados, Ator ator);

    void atualizarSecretaria(String secretariaId, DadosSecretaria dados, Ator ator);

    Criado criarSetor(DadosSetor dados, Ator ator);

    void atualizarSetor(String setorId, DadosSetor dados, Ator ator);

    UsuarioCriado criarUsuario(DadosUsuario dados, Ator ator);

    void atualizarUsuario(String usuarioId, DadosUsuario dados, Ator ator);

    void redefinirSenhaUsuario(String usuarioId, String hashSenha, Ator ator);

    void redefinirMfaUsuario(String usuarioId, Ator ator);

    void vincularUsuario(String usuarioId, String setorId, boolean padrao, Ator ator);

    void atualizarVinculo(String usuarioId, String setorId, boolean padrao, boolean ativo, Ator ator);

    void alterarSituacaoVinculo(String usuarioId, String setorId, boolean ativo, Ator ator);

    /** Tipo da conta; falha como não encontrado se o usuário não existir. */
    TipoUsuario obterTipoUsuario(String usuarioId);

    /** Concede ou retira uma permissão do vínculo usuário-setor. */
    void definirPermissao(String usuarioId, String setorId, String codigoPermissao, boolean concedida, Ator ator);
}
