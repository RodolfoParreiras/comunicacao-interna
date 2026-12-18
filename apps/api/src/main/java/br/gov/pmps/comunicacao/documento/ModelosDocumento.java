package br.gov.pmps.comunicacao.documento;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Registros do núcleo documental. Os nomes JSON seguem o contrato da interface web. */
public final class ModelosDocumento {

    private ModelosDocumento() {
    }

    public record FiltrosListagem(String caixa, String busca, String buscaCorpo, String tipoDocumentalId, String setorOrigemId,
            String setorDestinoId, String atencao, Instant dataInicial, Instant dataFinal, int pagina, int tamanhoPagina) {
    }

    /** Dados de criação ou edição do rascunho; o conteúdo já chega sanitizado. */
    public record DadosRascunho(String tipoDocumentalId, String assunto, String conteudo, Instant prazo, boolean enviarTodos,
            List<String> setoresDestinatarios) {
    }

    public record ItemListagem(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("status") String status,
            @JsonProperty("accessLevel") String nivelAcesso,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("originSecretariatName") String nomeSecretariaOrigem,
            @JsonProperty("originAcronym") String siglaOrigem,
            @JsonProperty("createdByName") String nomeElaborador,
            @JsonProperty("updatedAt") Instant atualizadoEm,
            @JsonProperty("sentAt") Instant enviadoEm,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("situation") String situacao) {
    }

    public record PaginaDocumentos(
            @JsonProperty("items") List<ItemListagem> itens,
            @JsonProperty("total") long total,
            @JsonProperty("page") int pagina,
            @JsonProperty("pageSize") int tamanhoPagina) {
    }

    public record Destinatario(
            @JsonProperty("unitId") String setorId,
            @JsonProperty("unitName") String nomeSetor,
            @JsonProperty("secretariatName") String nomeSecretaria,
            @JsonProperty("userId") String usuarioId,
            @JsonProperty("userName") String nomeUsuario) {
    }

    public record AssinaturaRegistrada(
            @JsonProperty("signerName") String nomeAssinante,
            @JsonProperty("signerJobTitle") String cargoAssinante,
            @JsonProperty("signerUnitName") String setorAssinante,
            @JsonProperty("validationCode") String codigoValidacao,
            @JsonProperty("signedAt") Instant assinadoEm,
            @JsonProperty("valid") boolean valida) {
    }

    public record Anexo(
            @JsonProperty("id") String id,
            @JsonProperty("originalName") String nomeOriginal,
            @JsonProperty("mimeType") String tipoMime,
            @JsonProperty("sizeBytes") long tamanho,
            @JsonProperty("sha256") String sha256,
            @JsonProperty("uploadedByName") String enviadoPor,
            @JsonProperty("createdAt") Instant criadoEm) {
    }

    public record Ciencia(
            @JsonProperty("userId") String usuarioId,
            @JsonProperty("userName") String nomeUsuario,
            @JsonProperty("unitName") String nomeSetor,
            @JsonProperty("acknowledgedAt") Instant cienteEm) {
    }

    public record Resposta(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("status") String status,
            @JsonProperty("sentAt") Instant enviadoEm) {
    }

    public record Referencia(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto) {
    }

    public record SolicitacaoAssinatura(
            @JsonProperty("id") String id,
            @JsonProperty("unitId") String setorId,
            @JsonProperty("unitName") String nomeSetor,
            @JsonProperty("secretariatName") String nomeSecretaria,
            @JsonProperty("status") String status,
            @JsonProperty("requestedAt") Instant solicitadaEm,
            @JsonProperty("completedAt") Instant concluidaEm,
            @JsonProperty("signerName") String nomeAssinante) {
    }

    public record VisaoUsuario(
            @JsonProperty("isAuthor") boolean elaborador,
            @JsonProperty("isRecipient") boolean destinatario,
            @JsonProperty("canSign") boolean podeAssinar,
            @JsonProperty("signedByCurrentUser") boolean assinadoPeloUsuario,
            @JsonProperty("pendingSignatureRequest") boolean solicitacaoPendente,
            @JsonProperty("canCancel") boolean podeCancelar) {
    }

    /** Dados do cancelamento de um documento enviado. */
    public record Cancelamento(
            @JsonProperty("cancelledAt") Instant canceladoEm,
            @JsonProperty("cancelledByName") String nomeResponsavel,
            @JsonProperty("reason") String motivo) {
    }

    public record InstituicaoEmitida(
            @JsonProperty("legalName") String razaoSocial,
            @JsonProperty("city") String cidade,
            @JsonProperty("state") String uf,
            @JsonProperty("stateName") String nomeEstado,
            @JsonProperty("hasCrest") boolean possuiBrasao) {
    }

    public record DetalheDocumento(
            @JsonProperty("id") String id,
            @JsonProperty("documentTypeId") String tipoDocumentalId,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("content") String conteudo,
            @JsonProperty("versionNumber") int versao,
            @JsonProperty("status") String status,
            @JsonProperty("accessLevel") String nivelAcesso,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("sendToAllUnits") boolean enviarTodos,
            @JsonProperty("originUnitId") String setorOrigemId,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("originSecretariatName") String nomeSecretariaOrigem,
            @JsonProperty("originAcronym") String siglaOrigem,
            @JsonProperty("createdByUserId") String elaboradorId,
            @JsonProperty("createdByName") String nomeElaborador,
            @JsonProperty("createdByJobTitle") String cargoElaborador,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("sentAt") Instant enviadoEm,
            @JsonProperty("updatedAt") Instant atualizadoEm,
            @JsonProperty("recipients") List<Destinatario> destinatarios,
            @JsonProperty("signatures") List<AssinaturaRegistrada> assinaturas,
            @JsonProperty("attachments") List<Anexo> anexos,
            @JsonProperty("acknowledgements") List<Ciencia> ciencias,
            @JsonProperty("acknowledgedByCurrentUser") boolean cientePeloUsuario,
            @JsonProperty("replies") List<Resposta> respostas,
            @JsonProperty("replyTo") Referencia respostaA,
            @JsonProperty("signatureRequests") List<SolicitacaoAssinatura> solicitacoesAssinatura,
            @JsonProperty("viewer") VisaoUsuario visao,
            @JsonProperty("issuedInstitution") InstituicaoEmitida instituicaoEmitida,
            @JsonProperty("cancellation") Cancelamento cancelamento) {

        public DocumentoEstado estado() {
            return DocumentoEstado.doCodigo(status);
        }
    }

    public record PrazoProximo(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("overdue") boolean vencido) {
    }

    public record AssinaturaPendente(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem) {
    }

    public record Recente(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("originSecretariatName") String nomeSecretariaOrigem,
            @JsonProperty("sentAt") Instant enviadoEm,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("viewed") boolean visualizado,
            @JsonProperty("acknowledged") boolean ciente) {
    }

    public record Notificacao(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("sentAt") Instant enviadoEm,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("category") String categoria) {
    }

    public record Painel(
            @JsonProperty("unread") long naoLidos,
            @JsonProperty("awaitingAcknowledgement") long aguardandoCiencia,
            @JsonProperty("dueSoon") long prazoProximo,
            @JsonProperty("overdue") long vencidos,
            @JsonProperty("drafts") long rascunhos,
            @JsonProperty("awaitingSignature") long aguardandoAssinatura,
            @JsonProperty("upcomingDeadlines") List<PrazoProximo> proximosPrazos,
            @JsonProperty("pendingSignatures") List<AssinaturaPendente> assinaturasPendentes,
            @JsonProperty("recent") List<Recente> recentes,
            @JsonProperty("notifications") List<Notificacao> notificacoes) {

        public static Painel vazio() {
            return new Painel(0, 0, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of());
        }
    }

    public record Periodo(@JsonProperty("from") Instant inicio, @JsonProperty("to") Instant fim) {
    }

    public record TotaisRelatorio(
            @JsonProperty("received") long recebidos,
            @JsonProperty("sent") long enviados,
            @JsonProperty("acknowledged") long cientes,
            @JsonProperty("pendingAcknowledgement") long cienciasPendentes,
            @JsonProperty("overdue") long vencidos,
            @JsonProperty("averageAcknowledgementHours") Double mediaHorasCiencia) {
    }

    public record MovimentoTipo(
            @JsonProperty("documentTypeId") String tipoDocumentalId,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("received") long recebidos,
            @JsonProperty("sent") long enviados) {
    }

    public record PendenciaCiencia(
            @JsonProperty("id") String id,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("subject") String assunto,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("sentAt") Instant enviadoEm,
            @JsonProperty("deadline") Instant prazo,
            @JsonProperty("overdue") boolean vencido) {
    }

    public record RelatorioOperacional(
            @JsonProperty("period") Periodo periodo,
            @JsonProperty("totals") TotaisRelatorio totais,
            @JsonProperty("byType") List<MovimentoTipo> porTipo,
            @JsonProperty("pending") List<PendenciaCiencia> pendencias) {
    }

    public record OpcaoTipo(@JsonProperty("id") String id, @JsonProperty("name") String nome, @JsonProperty("templateBody") String modelo) {
    }

    public record OpcaoSetor(
            @JsonProperty("id") String id,
            @JsonProperty("name") String nome,
            @JsonProperty("secretariatName") String nomeSecretaria,
            @JsonProperty("readOnly") boolean apenasLeitura) {
    }

    public record OpcoesDocumento(
            @JsonProperty("documentTypes") List<OpcaoTipo> tipos,
            @JsonProperty("units") List<OpcaoSetor> setores,
            @JsonProperty("users") List<Object> usuarios) {
    }

    public record ValidacaoAssinatura(
            @JsonProperty("valid") boolean valida,
            @JsonProperty("validationCode") String codigoValidacao,
            @JsonProperty("documentNumber") String numero,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originName") String origem,
            @JsonProperty("signerName") String nomeAssinante,
            @JsonProperty("signerJobTitle") String cargoAssinante,
            @JsonProperty("signedAt") Instant assinadoEm,
            @JsonProperty("contentHash") String hashConteudo,
            @JsonProperty("documentCancelledAt") Instant documentoCanceladoEm,
            @JsonProperty("signatures") List<AssinanteValidado> assinaturas) {
    }

    /** Cada assinatura do documento no validador público, sem o código de validação das demais. */
    public record AssinanteValidado(
            @JsonProperty("signerName") String nomeAssinante,
            @JsonProperty("signerJobTitle") String cargoAssinante,
            @JsonProperty("signerUnitName") String setorAssinante,
            @JsonProperty("signedAt") Instant assinadoEm,
            @JsonProperty("valid") boolean valida,
            @JsonProperty("current") boolean consultada) {
    }

    /** Instituição usada no cabeçalho do documento (vigente nos rascunhos, retratada no envio dos enviados). */
    public record InstituicaoDocumento(
            @JsonProperty("legalName") String razaoSocial,
            @JsonProperty("city") String cidade,
            @JsonProperty("state") String uf,
            @JsonProperty("crestFileName") String arquivoBrasao,
            @JsonProperty("crestMimeType") String tipoBrasao,
            @JsonProperty("stateName") String nomeEstado) {

        public static InstituicaoDocumento padrao() {
            return new InstituicaoDocumento("Prefeitura Municipal de Paraíba do Sul", "Paraíba do Sul", "RJ", null, null, "Estado do Rio de Janeiro");
        }

        /** Retratos emitidos antes do campo Estado não o têm: usam o nome do Estado vigente. */
        public InstituicaoDocumento comEstadoPadrao(String nomeEstadoVigente) {
            return nomeEstado != null ? this : new InstituicaoDocumento(razaoSocial, cidade, uf, arquivoBrasao, tipoBrasao, nomeEstadoVigente);
        }
    }


    public record AnexoArmazenado(String nomeArmazenado, String nomeOriginal, String tipoMime, long tamanho) {
    }

    public record Assinado(@JsonProperty("validationCode") String codigoValidacao, @JsonProperty("signedAt") Instant assinadoEm) {
    }

    public record Enviado(@JsonProperty("documentNumber") String numero) {
    }

    public record Cientificado(@JsonProperty("acknowledgedAt") Instant cienteEm) {
    }

    public record Identificador(@JsonProperty("id") String id) {
    }

    public record Identificadores(@JsonProperty("ids") List<String> ids) {
    }

    /** Retrato institucional gravado no envio (coluna issued_snapshot, versão 1). */
    public record RetratoEmissao(
            @JsonProperty("version") int versao,
            @JsonProperty("institution") InstituicaoDocumento instituicao,
            @JsonProperty("typeName") String nomeTipo,
            @JsonProperty("originUnitName") String nomeSetorOrigem,
            @JsonProperty("originSecretariatName") String nomeSecretariaOrigem,
            @JsonProperty("createdByName") String nomeElaborador,
            @JsonProperty("createdByJobTitle") String cargoElaborador,
            @JsonProperty("recipients") List<SetorRetratado> destinatarios,
            @JsonProperty("signerUnits") Map<String, String> setoresAssinantes,
            @JsonProperty("footer") RodapeDocumento rodape) {
    }

    public record SetorRetratado(
            @JsonProperty("unitId") String setorId,
            @JsonProperty("unitName") String nomeSetor,
            @JsonProperty("secretariatName") String nomeSecretaria) {
    }
}
