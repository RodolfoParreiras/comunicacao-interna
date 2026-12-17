package br.gov.pmps.comunicacao.documento;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Strategy das caixas documentais: cada caixa fornece a condição SQL de visibilidade sobre a tabela
 * {@code documents d}, parametrizada por {@code :usuario} e {@code :setor}. A caixa "todos" é um Composite
 * das demais. A fábrica {@link #doCodigo(String)} seleciona a estratégia pelo código usado na API.
 */
public abstract class CaixaDocumental {

    /** O setor ativo não está em modo apenas leitura (rascunhos e assinaturas ficam ocultos nesse modo). */
    static final String SETOR_GRAVAVEL = "not exists (select 1 from units ro where ro.id = :setor::uuid and ro.read_only)";

    public abstract String getCodigo();

    public abstract String condicao();

    /** Coluna de data usada nos filtros de período desta caixa. */
    public String colunaData() {
        return "d.updated_at";
    }

    private static final Map<String, CaixaDocumental> CAIXAS = Map.of(
            "inbox", new Entrada(),
            "sent", new Enviados(),
            "drafts", new Rascunhos(),
            "signatures", new Assinaturas(),
            "cancelled", new Cancelados(),
            "all", new Todos(List.of(new Entrada(), new Enviados(), new Rascunhos(), new Assinaturas(), new Cancelados())));

    public static CaixaDocumental doCodigo(String codigo) {
        CaixaDocumental caixa = CAIXAS.get(codigo);
        if (caixa == null) {
            throw new IllegalArgumentException("Caixa documental desconhecida.");
        }
        return caixa;
    }

    /** Documentos enviados ao usuário ou ao setor ativo (os confidenciais só ao destinatário nominal). */
    static final class Entrada extends CaixaDocumental {
        public String getCodigo() {
            return "inbox";
        }

        public String condicao() {
            return "(d.status = 'SENT' and exists (select 1 from document_recipients dr where dr.document_id = d.id and "
                    + "(dr.user_id = :usuario::uuid or (dr.user_id is null and dr.unit_id = :setor::uuid and d.access_level <> 'CONFIDENTIAL'))))";
        }

        @Override
        public String colunaData() {
            return "d.sent_at";
        }
    }

    static final class Enviados extends CaixaDocumental {
        public String getCodigo() {
            return "sent";
        }

        public String condicao() {
            return "(d.status = 'SENT' and d.origin_unit_id = :setor::uuid and (d.access_level <> 'CONFIDENTIAL' or d.created_by_user_id = :usuario::uuid))";
        }

        @Override
        public String colunaData() {
            return "d.sent_at";
        }
    }

    /** Rascunhos são visíveis somente ao elaborador, no setor de origem. */
    static final class Rascunhos extends CaixaDocumental {
        public String getCodigo() {
            return "drafts";
        }

        public String condicao() {
            return "(d.status = 'DRAFT' and d.origin_unit_id = :setor::uuid and d.created_by_user_id = :usuario::uuid and " + SETOR_GRAVAVEL + ")";
        }
    }

    /** Rascunhos de outros setores com assinatura pendente solicitada ao setor ativo. */
    static final class Assinaturas extends CaixaDocumental {
        public String getCodigo() {
            return "signatures";
        }

        public String condicao() {
            return "(d.status = 'DRAFT' and exists (select 1 from document_signature_requests sr where sr.document_id = d.id "
                    + "and sr.unit_id = :setor::uuid and sr.status = 'PENDING') and " + SETOR_GRAVAVEL + ")";
        }
    }

    /** Documentos cancelados, visíveis a quem os via quando circulavam: o setor de origem e os destinatários. */
    static final class Cancelados extends CaixaDocumental {
        public String getCodigo() {
            return "cancelled";
        }

        public String condicao() {
            return "(d.status = 'CANCELLED' and ((d.origin_unit_id = :setor::uuid and (d.access_level <> 'CONFIDENTIAL' or d.created_by_user_id = :usuario::uuid))"
                    + " or exists (select 1 from document_recipients dr where dr.document_id = d.id and "
                    + "(dr.user_id = :usuario::uuid or (dr.user_id is null and dr.unit_id = :setor::uuid and d.access_level <> 'CONFIDENTIAL')))))";
        }

        @Override
        public String colunaData() {
            return "d.cancelled_at";
        }
    }

    static final class Todos extends CaixaDocumental {
        private final List<CaixaDocumental> caixas;

        Todos(List<CaixaDocumental> caixas) {
            this.caixas = caixas;
        }

        public String getCodigo() {
            return "all";
        }

        public String condicao() {
            return caixas.stream().map(CaixaDocumental::condicao).collect(Collectors.joining(" or ", "(", ")"));
        }
    }

    /**
     * Acesso ao detalhe do documento: as caixas do usuário e, para setores convidados a assinar, o rascunho
     * com solicitação pendente ou o documento cuja assinatura solicitada já foi registrada.
     */
    public static String condicaoAcesso() {
        return "(" + new Rascunhos().condicao() + " or " + new Enviados().condicao() + " or " + new Entrada().condicao()
                + " or " + new Cancelados().condicao() + " or (exists (select 1 from document_signature_requests sr where sr.document_id = d.id and sr.unit_id = :setor::uuid"
                + " and ((sr.status = 'PENDING' and d.status = 'DRAFT') or sr.status = 'SIGNED')) and " + SETOR_GRAVAVEL + "))";
    }
}
