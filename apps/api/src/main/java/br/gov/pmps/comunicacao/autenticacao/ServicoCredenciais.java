package br.gov.pmps.comunicacao.autenticacao;

import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.ConfiguracaoMfa;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.EventoAutenticacao;
import br.gov.pmps.comunicacao.autenticacao.ModelosAutenticacao.SessaoAutenticada;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GeradorQrCode;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.configuracao.Ambiente;

/** Casos de uso das credenciais da própria conta: troca de senha, cadastro de MFA e reautenticação. */
public class ServicoCredenciais {

    private static final String EMISSOR_MFA = "PMPS Comunicação Interna";

    /** Dados exibidos uma única vez para cadastrar o aplicativo autenticador. */
    public record CadastroMfa(String chaveManual, String qrCodeDataUrl) {
    }

    private final RepositorioAutenticacao repositorio;
    private final CodificadorSenha codificador;
    private final Ambiente ambiente;

    public ServicoCredenciais(RepositorioAutenticacao repositorio, CodificadorSenha codificador, Ambiente ambiente) {
        this.repositorio = repositorio;
        this.codificador = codificador;
        this.ambiente = ambiente;
    }

    /** A nova senha não pode repetir a senha inicial; as demais sessões do usuário são revogadas pelo repositório. */
    public void trocarSenha(SessaoAutenticada sessao, String token, String novaSenha) {
        if (novaSenha.equals(ambiente.initialUserPassword())) {
            throw FalhaNegocio.dadosInvalidos("Use uma nova senha com pelo menos 8 caracteres, diferente da senha inicial.");
        }
        repositorio.alterarSenha(sessao.usuario().id(), codificador.gerarHash(novaSenha), TokenSessao.hash(token), Tempo.agora());
    }

    public CadastroMfa iniciarMfa(SessaoAutenticada sessao) {
        if (sessao.usuario().tipo() != TipoUsuario.ADMINISTRADOR) {
            throw FalhaNegocio.acessoNegado("MFA obrigatório somente para administradores nesta etapa.");
        }
        ConfiguracaoMfa atual = repositorio.obterConfiguracaoMfa(sessao.usuario().id());
        if (atual != null && atual.ativo()) {
            throw FalhaNegocio.conflito("A autenticação em dois fatores já está ativa.");
        }
        String segredo = AutenticacaoDoisFatores.gerarSegredo();
        repositorio.iniciarCadastroMfa(sessao.usuario().id(), AutenticacaoDoisFatores.cifrarSegredo(segredo, ambiente.mfaEncryptionSecret()));
        String rotulo = sessao.usuario().email() != null ? sessao.usuario().email() : sessao.usuario().id();
        String uri = AutenticacaoDoisFatores.uri(segredo, rotulo, EMISSOR_MFA);
        return new CadastroMfa(segredo, GeradorQrCode.dataUrl(uri, 220));
    }

    /** Código ausente ou malformado recebe a mesma resposta de um código incorreto. */
    public void confirmarMfa(SessaoAutenticada sessao, String codigo) {
        if (sessao.usuario().tipo() != TipoUsuario.ADMINISTRADOR) {
            throw FalhaNegocio.acessoNegado("Operação não autorizada.");
        }
        ConfiguracaoMfa configuracao = repositorio.obterConfiguracaoMfa(sessao.usuario().id());
        if (codigo == null || configuracao == null || configuracao.segredoCifrado() == null
                || !AutenticacaoDoisFatores.verificarTotp(AutenticacaoDoisFatores.decifrarSegredo(configuracao.segredoCifrado(), ambiente.mfaEncryptionSecret()),
                        codigo, System.currentTimeMillis())) {
            throw FalhaNegocio.dadosInvalidos("Código temporário inválido.");
        }
        repositorio.ativarMfa(sessao.usuario().id());
    }

    /** Reautenticação para operações sensíveis; a falha é auditada e respondida de forma genérica. */
    public void confirmarIdentidade(String usuarioId, String senha, String agenteUsuario, String permissao) {
        if (!repositorio.verificarSenhaUsuario(usuarioId, senha)) {
            repositorio.registrarEvento(new EventoAutenticacao(usuarioId, TipoEventoAutenticacao.ACESSO_NEGADO, null, agenteUsuario,
                    Mapas.de("permission", permissao, "reason", "REAUTHENTICATION_FAILED")));
            throw FalhaNegocio.reautenticacaoRecusada("Não foi possível confirmar sua identidade.");
        }
    }
}
