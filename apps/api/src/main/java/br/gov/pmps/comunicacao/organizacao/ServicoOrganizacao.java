package br.gov.pmps.comunicacao.organizacao;

import java.nio.file.Path;
import java.util.UUID;

import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema;
import br.gov.pmps.comunicacao.banco.CatalogoRbacSistema.PermissaoSistema;
import br.gov.pmps.comunicacao.autenticacao.CodificadorSenha;
import br.gov.pmps.comunicacao.autenticacao.TipoUsuario;
import br.gov.pmps.comunicacao.comum.ArmazenamentoArquivos;
import br.gov.pmps.comunicacao.comum.ArquivoGerado;
import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.TipoArquivo;
import br.gov.pmps.comunicacao.configuracao.Ambiente;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Criado;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSecretaria;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosSetor;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.DadosUsuario;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.EstruturaOrganizacional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.Instituicao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.MarcaInstitucional;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.PoliticaRetencao;
import br.gov.pmps.comunicacao.organizacao.ModelosOrganizacao.UsuarioCriado;

/**
 * Casos de uso da estrutura organizacional. Concentra as regras que protegem o próprio acesso do administrador,
 * a senha inicial das contas e o armazenamento do brasão; a persistência fica no repositório.
 */
public class ServicoOrganizacao {

    private static final long LIMITE_BRASAO = 2L * 1024 * 1024;

    private final RepositorioOrganizacao repositorio;
    private final CodificadorSenha codificador;
    private final ArmazenamentoArquivos arquivos;
    private final Ambiente ambiente;

    public ServicoOrganizacao(RepositorioOrganizacao repositorio, CodificadorSenha codificador, ArmazenamentoArquivos arquivos, Ambiente ambiente) {
        this.repositorio = repositorio;
        this.codificador = codificador;
        this.arquivos = arquivos;
        this.ambiente = ambiente;
    }

    // ---------------------------------------------------------------- marca institucional

    public MarcaInstitucional obterMarca() {
        return repositorio.obterMarca();
    }

    public ArquivoGerado obterBrasao() {
        MarcaInstitucional marca = repositorio.obterMarca();
        if (marca.arquivoBrasao() == null || marca.tipoBrasao() == null || !ArmazenamentoArquivos.nomeSimples(marca.arquivoBrasao())) {
            throw FalhaNegocio.naoEncontrado("Brasão não cadastrado.");
        }
        byte[] conteudo = arquivos.ler(null, marca.arquivoBrasao());
        if (conteudo == null) {
            throw FalhaNegocio.naoEncontrado("Brasão não localizado.");
        }
        return new ArquivoGerado(marca.arquivoBrasao(), marca.tipoBrasao(), conteudo);
    }

    /** O tipo declarado deve coincidir com o detectado pelo conteúdo; falha na gravação no banco remove o arquivo. */
    public void atualizarBrasao(byte[] conteudo, String tipoDeclarado, Ator ator) {
        if (conteudo == null || conteudo.length == 0 || conteudo.length > LIMITE_BRASAO) {
            throw FalhaNegocio.dadosInvalidos("Arquivo do brasão inválido ou acima de 2 MB.");
        }
        TipoArquivo.Detectado detectado = TipoArquivo.detectarImagemBrasao(conteudo).orElse(null);
        if (detectado == null || !detectado.tipoMime().equals(tipoDeclarado)) {
            throw FalhaNegocio.dadosInvalidos("Use um brasão PNG, JPEG ou WebP válido.");
        }
        String nomeArquivo = "institution-crest-" + UUID.randomUUID() + "." + detectado.extensao();
        Path arquivo = arquivos.gravarNovo(null, nomeArquivo, conteudo);
        try {
            repositorio.atualizarBrasao(nomeArquivo, detectado.tipoMime(), ator);
        } catch (RuntimeException erro) {
            arquivos.removerSilenciosamente(arquivo);
            throw erro;
        }
    }

    // ---------------------------------------------------------------- configurações

    public EstruturaOrganizacional listar() {
        return repositorio.listar();
    }

    public void atualizarInstituicao(Instituicao dados, Ator ator) {
        repositorio.atualizarInstituicao(dados, ator);
    }

    public void atualizarPoliticaRetencao(PoliticaRetencao dados, Ator ator) {
        repositorio.atualizarPoliticaRetencao(dados, ator);
    }

    // ---------------------------------------------------------------- secretarias e setores

    public Criado criarSecretaria(DadosSecretaria dados, Ator ator) {
        return repositorio.criarSecretaria(dados, ator);
    }

    public void atualizarSecretaria(String secretariaId, DadosSecretaria dados, Ator ator) {
        repositorio.atualizarSecretaria(secretariaId, dados, ator);
    }

    public Criado criarSetor(DadosSetor dados, Ator ator) {
        return repositorio.criarSetor(dados, ator);
    }

    public void atualizarSetor(String setorId, DadosSetor dados, Ator ator) {
        repositorio.atualizarSetor(setorId, dados, ator);
    }

    // ---------------------------------------------------------------- contas

    /** Toda conta nova recebe a senha inicial institucional e deverá trocá-la no primeiro acesso. */
    public UsuarioCriado criarUsuario(DadosUsuario dados, Ator ator) {
        DadosUsuario comSenha = new DadosUsuario(dados.nome(), dados.login(), dados.email(), dados.cpf(), dados.matricula(), dados.cargo(),
                dados.ativo(), dados.tipo(), codificador.gerarHash(ambiente.initialUserPassword()));
        return repositorio.criarUsuario(comSenha, ator);
    }

    public void atualizarUsuario(String usuarioId, DadosUsuario dados, Ator ator) {
        if (usuarioId.equals(ator.usuarioId()) && (!dados.ativo() || dados.tipo() != TipoUsuario.ADMINISTRADOR)) {
            throw FalhaNegocio.dadosInvalidos("Não é permitido inativar ou remover o próprio acesso administrativo.");
        }
        repositorio.atualizarUsuario(usuarioId, dados, ator);
    }

    public void redefinirSenha(String usuarioId, Ator ator) {
        if (usuarioId.equals(ator.usuarioId())) {
            throw FalhaNegocio.dadosInvalidos("Use a alteração de senha da própria conta.");
        }
        repositorio.redefinirSenhaUsuario(usuarioId, codificador.gerarHash(ambiente.initialUserPassword()), ator);
    }

    public void redefinirMfa(String usuarioId, Ator ator) {
        if (usuarioId.equals(ator.usuarioId())) {
            throw FalhaNegocio.dadosInvalidos("Outro administrador deve redefinir o seu MFA.");
        }
        repositorio.redefinirMfaUsuario(usuarioId, ator);
    }

    // ---------------------------------------------------------------- vínculos, perfis e permissões

    public void vincularUsuario(String usuarioId, String setorId, boolean padrao, Ator ator) {
        repositorio.vincularUsuario(usuarioId, setorId, padrao, ator);
    }

    public void atualizarVinculo(String usuarioId, String setorId, boolean padrao, boolean ativo, Ator ator) {
        exigirQueNaoInativeProprioSetor(usuarioId, setorId, ativo, ator);
        repositorio.atualizarVinculo(usuarioId, setorId, padrao, ativo, ator);
    }

    public void alterarSituacaoVinculo(String usuarioId, String setorId, boolean ativo, Ator ator) {
        exigirQueNaoInativeProprioSetor(usuarioId, setorId, ativo, ator);
        repositorio.alterarSituacaoVinculo(usuarioId, setorId, ativo, ator);
    }

    /**
     * Concede ou retira uma permissão de qualquer vínculo usuário-setor (o setor não precisa ser o ativo do administrador). Ninguém altera as próprias permissões, e as
     * permissões administrativas só podem ser concedidas a contas do tipo Administrador (com MFA obrigatório).
     */
    public void definirPermissao(String usuarioId, String setorId, String codigoPermissao, boolean concedida, Ator ator) {
        if (usuarioId.equals(ator.usuarioId())) {
            // Administradores (MFA obrigatório) podem ajustar as próprias permissões em qualquer vínculo.
            if (repositorio.obterTipoUsuario(usuarioId) != TipoUsuario.ADMINISTRADOR) {
                throw FalhaNegocio.dadosInvalidos("Somente administradores podem alterar as próprias permissões.");
            }
        }
        PermissaoSistema permissao = CatalogoRbacSistema.permissao(codigoPermissao)
                .orElseThrow(() -> FalhaNegocio.dadosInvalidos("Permissão inexistente."));
        if (concedida && permissao.administrativa() && repositorio.obterTipoUsuario(usuarioId) != TipoUsuario.ADMINISTRADOR) {
            throw FalhaNegocio.dadosInvalidos("Permissões administrativas só podem ser concedidas a contas do tipo Administrador, "
                    + "que exigem autenticação em dois fatores.");
        }
        repositorio.definirPermissao(usuarioId, setorId, codigoPermissao, concedida, ator);
    }

    private static void exigirQueNaoInativeProprioSetor(String usuarioId, String setorId, boolean ativo, Ator ator) {
        if (!ativo && usuarioId.equals(ator.usuarioId()) && setorId.equals(ator.setorId())) {
            throw FalhaNegocio.dadosInvalidos("Não é permitido inativar o próprio acesso ao setor atual.");
        }
    }
}
