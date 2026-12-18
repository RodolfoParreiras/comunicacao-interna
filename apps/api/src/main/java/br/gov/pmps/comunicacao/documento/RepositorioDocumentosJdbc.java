package br.gov.pmps.comunicacao.documento;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Collator;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.transaction.support.TransactionTemplate;

import br.gov.pmps.comunicacao.comum.Ator;
import br.gov.pmps.comunicacao.comum.FalhaNegocio;
import br.gov.pmps.comunicacao.comum.GravadorAuditoria;
import br.gov.pmps.comunicacao.comum.Json;
import br.gov.pmps.comunicacao.comum.Mapas;
import br.gov.pmps.comunicacao.comum.PadraoBusca;
import br.gov.pmps.comunicacao.comum.Tempo;
import br.gov.pmps.comunicacao.comum.Textos;
import br.gov.pmps.comunicacao.documento.IntegridadeAssinatura.ConteudoAssinado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Anexo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AnexoArmazenado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinanteValidado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Assinado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Cancelamento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinaturaPendente;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.AssinaturaRegistrada;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Ciencia;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Cientificado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DadosRascunho;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Destinatario;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.DetalheDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Enviado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.FiltrosListagem;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificador;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Identificadores;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.InstituicaoEmitida;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.ItemListagem;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.MovimentoTipo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Notificacao;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.OpcaoSetor;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.OpcaoTipo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.OpcoesDocumento;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PaginaDocumentos;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Painel;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PendenciaCiencia;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Periodo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.PrazoProximo;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Recente;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Referencia;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RelatorioOperacional;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.Resposta;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.RetratoEmissao;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.SetorRetratado;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.SolicitacaoAssinatura;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.TotaisRelatorio;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.ValidacaoAssinatura;
import br.gov.pmps.comunicacao.documento.ModelosDocumento.VisaoUsuario;
import br.gov.pmps.comunicacao.tipodocumental.EscopoNumeracao;

public class RepositorioDocumentosJdbc implements RepositorioDocumentos {

    private static final String VISTO = "exists (select 1 from document_views dv where dv.document_id = d.id and dv.user_id = :usuario::uuid and dv.unit_id = :setor::uuid)";
    private static final String CIENTE = "exists (select 1 from document_acknowledgements da where da.document_id = d.id and da.user_id = :usuario::uuid and da.unit_id = :setor::uuid)";
    private static final String NAO_VISTO = "not " + VISTO;
    private static final String SEM_CIENCIA = "not " + CIENTE;
    private static final String RASCUNHO_DO_ATOR = "d.status = 'DRAFT' and d.origin_unit_id = :setor::uuid and d.created_by_user_id = :usuario::uuid";
    private static final String NAO_ENCONTRADO = "Documento não encontrado ou acesso não autorizado.";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final JdbcClient banco;
    private final TransactionTemplate transacao;
    private final GravadorAuditoria auditoria;
    private final String segredoAssinatura;

    public RepositorioDocumentosJdbc(JdbcClient banco, TransactionTemplate transacao, String segredoAssinatura) {
        this.banco = banco;
        this.transacao = transacao;
        this.auditoria = new GravadorAuditoria(banco);
        this.segredoAssinatura = segredoAssinatura;
    }

    private StatementSpec sql(String consulta, Ator ator) {
        return banco.sql(consulta).param("usuario", ator.usuarioId()).param("setor", ator.setorId());
    }

    private static Instant ler(ResultSet linha, String coluna) throws SQLException {
        return Tempo.ler(linha, coluna);
    }

    // ---------------------------------------------------------------- opções e rascunhos

    @Override
    public OpcoesDocumento obterOpcoes(Ator ator) {
        List<OpcaoTipo> tipos = banco.sql("select id, name, template_body from document_types where active order by name")
                .query((l, n) -> new OpcaoTipo(l.getString("id"), l.getString("name"), l.getString("template_body")))
                .list();
        List<OpcaoSetor> setores = sql("""
                select u.id, u.name, s.name as secretariat_name, u.read_only
                from units u inner join secretariats s on u.secretariat_id = s.id
                where u.active and s.active and u.id <> :setor::uuid
                order by s.name, u.name
                """, ator)
                .query((l, n) -> new OpcaoSetor(l.getString("id"), l.getString("name"), l.getString("secretariat_name"), l.getBoolean("read_only")))
                .list();
        return new OpcoesDocumento(tipos, setores, List.of());
    }

    @Override
    public Identificador criarRascunho(DadosRascunho dados, Ator ator) {
        return transacao.execute(estado -> {
            List<String> destinatarios = validarRascunho(dados, ator.setorId());
            String id = sql("""
                    insert into documents (document_type_id, origin_unit_id, created_by_user_id, subject, access_level, send_to_all_units, deadline)
                    values (:tipo::uuid, :setor::uuid, :usuario::uuid, :assunto, 'INTERNAL', :todos, :prazo) returning id
                    """, ator)
                    .param("tipo", dados.tipoDocumentalId())
                    .param("assunto", dados.assunto())
                    .param("todos", dados.enviarTodos())
                    .param("prazo", Tempo.sql(dados.prazo()))
                    .query(String.class)
                    .single();
            inserirVersao(id, 1, dados.assunto(), dados.conteudo(), ator);
            substituirDestinatarios(id, destinatarios);
            auditoria.registrar(ator, "DOCUMENT_DRAFT_CREATED", "document", id,
                    Mapas.de("sendToAllUnits", dados.enviarTodos(), "recipientCount", destinatarios.size()));
            return new Identificador(id);
        });
    }

    @Override
    public void atualizarRascunho(String id, DadosRascunho dados, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            boolean editavel = sql("select d.id from documents d where d.id = :id::uuid and " + RASCUNHO_DO_ATOR + " for update", ator)
                    .param("id", id).query(String.class).optional().isPresent();
            if (!editavel) {
                throw FalhaNegocio.naoEncontrado("Rascunho não encontrado ou não editável por este usuário.");
            }
            if (possuiAssinatura(id)) {
                throw FalhaNegocio.conflito("O documento assinado está bloqueado para edição. Crie outro rascunho para alterar o conteúdo.");
            }
            List<String> destinatarios = validarRascunho(dados, ator.setorId());
            int versao = banco.sql("select coalesce(max(version_number), 0) from document_versions where document_id = :id::uuid")
                    .param("id", id).query(Integer.class).single() + 1;
            banco.sql("""
                    update documents set document_type_id = :tipo::uuid, subject = :assunto, access_level = 'INTERNAL', send_to_all_units = :todos,
                        deadline = :prazo, updated_at = :agora
                    where id = :id::uuid
                    """)
                    .param("tipo", dados.tipoDocumentalId())
                    .param("assunto", dados.assunto())
                    .param("todos", dados.enviarTodos())
                    .param("prazo", Tempo.sql(dados.prazo()))
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", id)
                    .update();
            inserirVersao(id, versao, dados.assunto(), dados.conteudo(), ator);
            substituirDestinatarios(id, destinatarios);
            auditoria.registrar(ator, "DOCUMENT_DRAFT_UPDATED", "document", id,
                    Mapas.de("versionNumber", versao, "sendToAllUnits", dados.enviarTodos(), "recipientCount", destinatarios.size()));
        });
    }

    private void inserirVersao(String documentoId, int versao, String assunto, String conteudo, Ator ator) {
        sql("""
                insert into document_versions (document_id, version_number, subject, content, created_by_user_id)
                values (:documento::uuid, :versao, :assunto, :conteudo, :usuario::uuid)
                """, ator)
                .param("documento", documentoId)
                .param("versao", versao)
                .param("assunto", assunto)
                .param("conteudo", conteudo)
                .update();
    }

    private boolean possuiAssinatura(String documentoId) {
        return banco.sql("select 1 from document_signatures where document_id = :id::uuid and revoked_at is null limit 1")
                .param("id", documentoId).query(Integer.class).optional().isPresent();
    }

    private List<String> validarRascunho(DadosRascunho dados, String setorOrigemId) {
        boolean tipoAtivo = banco.sql("select 1 from document_types where id = :tipo::uuid and active")
                .param("tipo", dados.tipoDocumentalId()).query(Integer.class).optional().isPresent();
        if (!tipoAtivo) {
            throw FalhaNegocio.dadosInvalidos("Selecione um tipo documental ativo.");
        }
        if (dados.enviarTodos()) {
            List<String> todos = banco.sql("""
                    select u.id from units u inner join secretariats s on u.secretariat_id = s.id
                    where u.active and not u.read_only and s.active and u.id <> :origem::uuid
                    order by s.name, u.name
                    """)
                    .param("origem", setorOrigemId).query(String.class).list();
            if (todos.isEmpty()) {
                throw FalhaNegocio.dadosInvalidos("Não há outro setor ativo para receber o documento.");
            }
            return todos;
        }
        if (dados.setoresDestinatarios().isEmpty()) {
            throw FalhaNegocio.dadosInvalidos("Selecione ao menos um setor destinatário ou marque o envio para todos os setores.");
        }
        Set<String> vistos = new HashSet<>();
        for (String setorId : dados.setoresDestinatarios()) {
            if (setorId.equals(setorOrigemId)) {
                throw FalhaNegocio.dadosInvalidos("O documento não pode ser enviado para o próprio setor.");
            }
            if (!vistos.add(setorId)) {
                throw FalhaNegocio.dadosInvalidos("Há destinatários duplicados.");
            }
            record SetorDestino(String nome, boolean apenasLeitura) {
            }
            SetorDestino setor = banco.sql("select name, read_only from units where id = :id::uuid and active")
                    .param("id", setorId)
                    .query((l, n) -> new SetorDestino(l.getString("name"), l.getBoolean("read_only")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.dadosInvalidos("Um dos setores destinatários está inativo."));
            if (setor.apenasLeitura()) {
                throw FalhaNegocio.dadosInvalidos("O setor " + setor.nome() + " está em modo apenas leitura e não pode receber documentos.");
            }
        }
        return dados.setoresDestinatarios();
    }

    private void substituirDestinatarios(String documentoId, List<String> setores) {
        banco.sql("delete from document_recipients where document_id = :id::uuid").param("id", documentoId).update();
        for (String setorId : setores) {
            banco.sql("""
                    insert into document_recipients (document_id, unit_id, user_id, recipient_key)
                    values (:documento::uuid, :setor::uuid, null, :chave)
                    """)
                    .param("documento", documentoId)
                    .param("setor", setorId)
                    .param("chave", "UNIT:" + setorId)
                    .update();
        }
    }

    // ---------------------------------------------------------------- envio e assinatura

    @Override
    public Enviado enviar(String id, Ator ator) {
        return transacao.execute(estado -> {
            String tipoDocumentalId = sql("select d.document_type_id from documents d where d.id = :id::uuid and " + RASCUNHO_DO_ATOR + " for update", ator)
                    .param("id", id).query(String.class).optional()
                    .orElseThrow(() -> FalhaNegocio.conflito("Rascunho não encontrado ou já enviado."));
            long destinatarios = banco.sql("select count(*) from document_recipients where document_id = :id::uuid").param("id", id).query(Long.class).single();
            if (destinatarios < 1) {
                throw FalhaNegocio.dadosInvalidos("Informe ao menos um destinatário antes do envio.");
            }
            long proprio = sql("select count(*) from document_recipients where document_id = :id::uuid and unit_id = :setor::uuid", ator)
                    .param("id", id).query(Long.class).single();
            if (proprio > 0) {
                throw FalhaNegocio.conflito("O documento não pode ser enviado para o próprio setor.");
            }
            String versaoId = ultimaVersaoId(id);
            boolean assinadoNaVersao = versaoId != null && banco.sql("""
                    select 1 from document_signatures where document_id = :id::uuid and document_version_id = :versao::uuid and revoked_at is null limit 1
                    """).param("id", id).param("versao", versaoId).query(Integer.class).optional().isPresent();
            if (!assinadoNaVersao) {
                throw FalhaNegocio.conflito("Assine o documento antes de enviá-lo.");
            }
            long pendentes = banco.sql("select count(*) from document_signature_requests where document_id = :id::uuid and status = 'PENDING'")
                    .param("id", id).query(Long.class).single();
            if (pendentes > 0) {
                throw FalhaNegocio.conflito("Há assinaturas solicitadas a outros setores ainda pendentes. Aguarde as assinaturas ou cancele as solicitações antes do envio.");
            }
            banco.sql("""
                    select u.name from document_recipients dr inner join units u on u.id = dr.unit_id
                    where dr.document_id = :id::uuid and u.read_only limit 1
                    """).param("id", id).query(String.class).optional().ifPresent(nome -> {
                        throw FalhaNegocio.conflito("O setor " + nome + " está em modo apenas leitura e não pode receber documentos. Crie um novo rascunho sem esse destinatário.");
                    });

            Instant emitidoEm = Tempo.agora();
            record Tipo(String nome, String escopo, boolean reinicioAnual) {
            }
            record Origem(String secretariaId, String nome, String sigla) {
            }
            Tipo tipo = banco.sql("select name, numbering_scope::text as numbering_scope, annual_reset from document_types where id = :tipo::uuid and active")
                    .param("tipo", tipoDocumentalId)
                    .query((l, n) -> new Tipo(l.getString("name"), l.getString("numbering_scope"), l.getBoolean("annual_reset")))
                    .optional().orElse(null);
            Origem origem = sql("select secretariat_id, name, acronym from units where id = :setor::uuid and active and not read_only", ator)
                    .query((l, n) -> new Origem(l.getString("secretariat_id"), l.getString("name"), l.getString("acronym")))
                    .optional().orElse(null);
            if (tipo == null || origem == null) {
                throw FalhaNegocio.conflito("Tipo documental inativo ou setor de origem inativo ou em modo apenas leitura.");
            }
            String chave = EscopoNumeracao.doCodigo(tipo.escopo()).chave(ator.setorId(), origem.secretariaId());
            int ano = tipo.reinicioAnual() ? emitidoEm.atZone(ZoneOffset.UTC).getYear() : 0;
            int sequencia = banco.sql("""
                    insert into numbering_sequences (document_type_id, scope_key, year, last_number) values (:tipo::uuid, :chave, :ano, 1)
                    on conflict (document_type_id, scope_key, year)
                    do update set last_number = numbering_sequences.last_number + 1, updated_at = :emitido
                    returning last_number
                    """)
                    .param("tipo", tipoDocumentalId)
                    .param("chave", chave)
                    .param("ano", ano)
                    .param("emitido", Tempo.sql(emitidoEm))
                    .query(Integer.class)
                    .single();
            String numero = EscopoNumeracao.formatar(sequencia, tipo.reinicioAnual(), ano);
            String siglaOrigem = siglaOrigem(origem.sigla(), origem.nome());
            RetratoEmissao retrato = montarRetrato(id, tipo.nome(), origem.nome(), origem.secretariaId(), ator.usuarioId());
            banco.sql("""
                    update documents set status = 'SENT', document_number = :numero, sequence_number = :sequencia, sequence_year = :ano,
                        origin_acronym = :sigla, sent_at = :emitido, updated_at = :emitido, issued_snapshot = :retrato::jsonb
                    where id = :id::uuid
                    """)
                    .param("numero", numero)
                    .param("sequencia", sequencia)
                    .param("ano", tipo.reinicioAnual() ? ano : null)
                    .param("sigla", siglaOrigem)
                    .param("emitido", Tempo.sql(emitidoEm))
                    .param("retrato", Json.escrever(retrato))
                    .param("id", id)
                    .update();
            auditoria.registrar(ator, "DOCUMENT_SENT", "document", id, Mapas.de("documentNumber", numero, "originAcronym", siglaOrigem));
            return new Enviado(numero);
        });
    }

    /** Sigla do setor de origem; sem sigla cadastrada, usa as iniciais das palavras com mais de duas letras. */
    static String siglaOrigem(String sigla, String nomeSetor) {
        if (sigla != null && !Textos.aparar(sigla).isEmpty()) {
            return Textos.aparar(sigla).toUpperCase(Locale.ROOT);
        }
        StringBuilder iniciais = new StringBuilder();
        for (String palavra : Textos.aparar(nomeSetor).split("\\s+")) {
            if (palavra.length() > 2) {
                iniciais.append(palavra.charAt(0));
            }
        }
        String resultado = iniciais.toString().toUpperCase(Locale.ROOT);
        resultado = resultado.substring(0, Math.min(resultado.length(), 20));
        return resultado.isEmpty() ? "SETOR" : resultado;
    }

    private String ultimaVersaoId(String documentoId) {
        return banco.sql("select id from document_versions where document_id = :id::uuid order by version_number desc limit 1")
                .param("id", documentoId).query(String.class).optional().orElse(null);
    }

    private RetratoEmissao montarRetrato(String documentoId, String nomeTipo, String nomeSetor, String secretariaId, String elaboradorId) {
        String nomeSecretaria = banco.sql("select name from secretariats where id = :id::uuid").param("id", secretariaId)
                .query(String.class).optional().orElse(null);
        record Elaborador(String nome, String cargo) {
        }
        Elaborador elaborador = banco.sql("select name, job_title from users where id = :id::uuid").param("id", elaboradorId)
                .query((l, n) -> new Elaborador(l.getString("name"), l.getString("job_title"))).optional().orElse(null);
        if (nomeSecretaria == null || elaborador == null) {
            throw FalhaNegocio.conflito("Não foi possível registrar a estrutura institucional do documento.");
        }
        InstituicaoDocumento atual = instituicaoVigente();
        RetratoEmissaoBuilder retrato = new RetratoEmissaoBuilder()
                .instituicao(atual)
                .tipo(nomeTipo)
                .origem(nomeSetor, nomeSecretaria)
                .elaborador(elaborador.nome(), elaborador.cargo())
                .rodape(rodapeVigente(secretariaId));
        banco.sql("""
                select u.id, u.name, s.name as secretariat_name
                from document_recipients dr inner join units u on dr.unit_id = u.id inner join secretariats s on u.secretariat_id = s.id
                where dr.document_id = :id::uuid order by s.name, u.name
                """).param("id", documentoId)
                .query((l, n) -> retrato.destinatario(l.getString("id"), l.getString("name"), l.getString("secretariat_name")))
                .list();
        banco.sql("""
                select ds.validation_code, u.name from document_signatures ds inner join units u on ds.signer_unit_id = u.id
                where ds.document_id = :id::uuid
                """).param("id", documentoId)
                .query((l, n) -> retrato.assinante(l.getString("validation_code"), l.getString("name")))
                .list();
        return retrato.build();
    }

    @Override
    public Assinado assinar(String id, Ator ator) {
        return transacao.execute(estado -> {
            // O bloqueio do rascunho impede edição concorrente entre a leitura do conteúdo e o registro da assinatura.
            record Documento(String status, String setorOrigemId, String elaboradorId) {
            }
            Documento documento = banco.sql("select status::text as status, origin_unit_id, created_by_user_id from documents where id = :id::uuid for update")
                    .param("id", id)
                    .query((l, n) -> new Documento(l.getString("status"), l.getString("origin_unit_id"), l.getString("created_by_user_id")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado(NAO_ENCONTRADO));
            if (!DocumentoEstado.doCodigo(documento.status()).permiteAssinatura()) {
                throw FalhaNegocio.conflito("A assinatura deve ser realizada no rascunho, antes do envio.");
            }
            boolean elaborador = documento.setorOrigemId().equals(ator.setorId()) && documento.elaboradorId().equals(ator.usuarioId());
            String solicitacaoId = elaborador ? null : sql("""
                    select id from document_signature_requests
                    where document_id = :id::uuid and unit_id = :setor::uuid and status = 'PENDING' for update
                    """, ator).param("id", id).query(String.class).optional().orElse(null);
            if (!elaborador && solicitacaoId == null) {
                boolean concluida = sql("select 1 from document_signature_requests where document_id = :id::uuid and unit_id = :setor::uuid and status = 'SIGNED' limit 1", ator)
                        .param("id", id).query(Integer.class).optional().isPresent();
                if (concluida) {
                    throw FalhaNegocio.conflito("A assinatura solicitada ao seu setor já foi registrada.");
                }
                throw FalhaNegocio.naoEncontrado(NAO_ENCONTRADO);
            }
            Assinado existente = sql("select validation_code, signed_at from document_signatures where document_id = :id::uuid and signer_user_id = :usuario::uuid limit 1", ator)
                    .param("id", id)
                    .query((l, n) -> new Assinado(l.getString("validation_code"), ler(l, "signed_at")))
                    .optional().orElse(null);
            if (existente != null && elaborador) {
                return existente;
            }
            if (existente != null) {
                throw FalhaNegocio.conflito("Você já assinou este documento. A assinatura solicitada ao setor deve ser feita por outro usuário.");
            }
            DetalheDocumento detalhe = obterPorId(id, ator);
            record Versao(String id, String conteudo) {
            }
            Versao versao = banco.sql("select id, content from document_versions where document_id = :id::uuid order by version_number desc limit 1")
                    .param("id", id).query((l, n) -> new Versao(l.getString("id"), l.getString("content"))).optional().orElse(null);
            record Assinante(String nome, String cargo) {
            }
            Assinante assinante = sql("select name, job_title from users where id = :usuario::uuid and active and status = 'ACTIVE'", ator)
                    .query((l, n) -> new Assinante(l.getString("name"), l.getString("job_title"))).optional().orElse(null);
            if (versao == null || assinante == null) {
                throw FalhaNegocio.conflito("Não foi possível identificar a versão ou o assinante.");
            }
            Instant assinadoEm = Tempo.agora();
            byte[] aleatorio = new byte[8];
            ALEATORIO.nextBytes(aleatorio);
            String codigo = HexFormat.of().formatHex(aleatorio).toUpperCase(Locale.ROOT);
            String hash = IntegridadeAssinatura.hashConteudo(new ConteudoAssinado(id, versao.id(), detalhe.tipoDocumentalId(), detalhe.assunto(),
                    versao.conteudo(), detalhe.prazo(), detalhe.enviarTodos(),
                    detalhe.destinatarios().stream().map(d -> d.setorId() + ":" + (d.usuarioId() == null ? "" : d.usuarioId())).toList(),
                    detalhe.anexos().stream().map(a -> a.id() + ":" + a.sha256()).toList(), detalhe.nivelAcesso(), detalhe.setorOrigemId()));
            String prova = IntegridadeAssinatura.prova(segredoAssinatura, hash, ator.usuarioId(), assinadoEm, codigo);
            String assinaturaId = sql("""
                    insert into document_signatures (document_id, document_version_id, signer_user_id, signer_unit_id, signer_name, signer_job_title,
                        validation_code, content_hash, signature_proof, signed_at)
                    values (:id::uuid, :versao::uuid, :usuario::uuid, :setor::uuid, :nome, :cargo, :codigo, :hash, :prova, :assinado)
                    returning id
                    """, ator)
                    .param("id", id)
                    .param("versao", versao.id())
                    .param("nome", assinante.nome())
                    .param("cargo", assinante.cargo() == null ? "Servidor(a) público(a)" : assinante.cargo())
                    .param("codigo", codigo)
                    .param("hash", hash)
                    .param("prova", prova)
                    .param("assinado", Tempo.sql(assinadoEm))
                    .query(String.class)
                    .single();
            if (solicitacaoId != null) {
                banco.sql("update document_signature_requests set status = 'SIGNED', signature_id = :assinatura::uuid, completed_at = :assinado where id = :id::uuid")
                        .param("assinatura", assinaturaId)
                        .param("assinado", Tempo.sql(assinadoEm))
                        .param("id", solicitacaoId)
                        .update();
            }
            Map<String, Object> metadados = Mapas.de("validationCode", codigo, "contentHash", hash);
            if (solicitacaoId != null) {
                metadados.put("signatureRequestId", solicitacaoId);
            }
            auditoria.registrar(ator, "DOCUMENT_SIGNED", "document", id, metadados);
            return new Assinado(codigo, assinadoEm);
        });
    }

    @Override
    public Identificadores solicitarAssinaturas(String id, List<String> setores, Ator ator) {
        return transacao.execute(estado -> {
            boolean elaborador = sql("select d.id from documents d where d.id = :id::uuid and " + RASCUNHO_DO_ATOR + " for update", ator)
                    .param("id", id).query(String.class).optional().isPresent();
            if (!elaborador) {
                throw FalhaNegocio.naoEncontrado("Somente o elaborador pode solicitar assinaturas neste rascunho.");
            }
            List<String> ids = new ArrayList<>();
            for (String setorId : new java.util.LinkedHashSet<>(setores)) {
                if (setorId.equals(ator.setorId())) {
                    throw FalhaNegocio.dadosInvalidos("A assinatura do próprio setor é feita diretamente no rascunho.");
                }
                record SetorConvidado(String nome, boolean apenasLeitura) {
                }
                SetorConvidado setor = banco.sql("""
                        select u.name, u.read_only from units u inner join secretariats s on u.secretariat_id = s.id
                        where u.id = :id::uuid and u.active and s.active
                        """).param("id", setorId)
                        .query((l, n) -> new SetorConvidado(l.getString("name"), l.getBoolean("read_only"))).optional()
                        .orElseThrow(() -> FalhaNegocio.dadosInvalidos("Um dos setores selecionados está inativo."));
                if (setor.apenasLeitura()) {
                    throw FalhaNegocio.dadosInvalidos("O setor " + setor.nome() + " está em modo apenas leitura e não pode assinar documentos.");
                }
                boolean jaSolicitado = banco.sql("""
                        select 1 from document_signature_requests where document_id = :documento::uuid and unit_id = :setor::uuid and status <> 'CANCELLED' limit 1
                        """).param("documento", id).param("setor", setorId).query(Integer.class).optional().isPresent();
                if (jaSolicitado) {
                    throw FalhaNegocio.conflito("O setor " + setor.nome() + " já possui solicitação de assinatura neste documento.");
                }
                String solicitacaoId = banco.sql("""
                        insert into document_signature_requests (document_id, unit_id, requested_by_user_id, requested_by_unit_id)
                        values (:documento::uuid, :convidado::uuid, :usuario::uuid, :setor::uuid) returning id
                        """)
                        .param("documento", id)
                        .param("convidado", setorId)
                        .param("usuario", ator.usuarioId())
                        .param("setor", ator.setorId())
                        .query(String.class)
                        .single();
                auditoria.registrar(ator, "DOCUMENT_SIGNATURE_REQUESTED", "document", id, Mapas.de("signatureRequestId", solicitacaoId, "unitId", setorId));
                ids.add(solicitacaoId);
            }
            return new Identificadores(ids);
        });
    }

    @Override
    public void cancelarSolicitacaoAssinatura(String id, String solicitacaoId, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            boolean elaborador = sql("select d.id from documents d where d.id = :id::uuid and " + RASCUNHO_DO_ATOR + " for update", ator)
                    .param("id", id).query(String.class).optional().isPresent();
            if (!elaborador) {
                throw FalhaNegocio.naoEncontrado("Somente o elaborador pode cancelar solicitações deste rascunho.");
            }
            record Solicitacao(String status, String setorId) {
            }
            Solicitacao solicitacao = banco.sql("""
                    select status::text as status, unit_id from document_signature_requests where id = :solicitacao::uuid and document_id = :id::uuid for update
                    """).param("solicitacao", solicitacaoId).param("id", id)
                    .query((l, n) -> new Solicitacao(l.getString("status"), l.getString("unit_id"))).optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado("Solicitação de assinatura não encontrada."));
            if (!"PENDING".equals(solicitacao.status())) {
                throw FalhaNegocio.conflito("Somente solicitações pendentes podem ser canceladas.");
            }
            banco.sql("update document_signature_requests set status = 'CANCELLED', cancelled_by_user_id = :usuario::uuid, completed_at = :agora where id = :id::uuid")
                    .param("usuario", ator.usuarioId())
                    .param("agora", Tempo.sql(Tempo.agora()))
                    .param("id", solicitacaoId)
                    .update();
            auditoria.registrar(ator, "DOCUMENT_SIGNATURE_REQUEST_CANCELLED", "document", id,
                    Mapas.de("signatureRequestId", solicitacaoId, "unitId", solicitacao.setorId()));
        });
    }

    // ---------------------------------------------------------------- cancelamento

    /**
     * Cancela um documento enviado pelo setor ativo. O documento não é apagado: muda para CANCELLED com data, responsável e
     * motivo, sai das caixas de entrada e de enviados e o número reservado não é reaproveitado.
     */
    @Override
    public void cancelar(String id, String motivo, Ator ator) {
        transacao.executeWithoutResult(estado -> {
            record Documento(String status, String numero) {
            }
            Documento documento = sql("""
                    select d.status::text as status, d.document_number from documents d
                    where d.id = :id::uuid and d.origin_unit_id = :setor::uuid
                      and (d.access_level <> 'CONFIDENTIAL' or d.created_by_user_id = :usuario::uuid)
                    for update
                    """, ator)
                    .param("id", id)
                    .query((l, n) -> new Documento(l.getString("status"), l.getString("document_number")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.naoEncontrado(NAO_ENCONTRADO));
            if (!DocumentoEstado.doCodigo(documento.status()).permiteCancelamento()) {
                throw FalhaNegocio.conflito("Somente documentos enviados podem ser cancelados.");
            }
            Instant agora = Tempo.agora();
            sql("""
                    update documents set status = 'CANCELLED', cancelled_at = :agora, cancelled_by_user_id = :usuario::uuid,
                        cancellation_reason = :motivo, updated_at = :agora
                    where id = :id::uuid
                    """, ator)
                    .param("id", id)
                    .param("agora", Tempo.sql(agora))
                    .param("motivo", motivo)
                    .update();
            auditoria.registrar(ator, "DOCUMENT_CANCELLED", "document", id,
                    Mapas.de("documentNumber", documento.numero(), "reason", motivo, "cancelledAt", Tempo.iso(agora)));
        });
    }

    // ---------------------------------------------------------------- recebimento

    @Override
    public Cientificado registrarCiencia(String id, Ator ator) {
        boolean destinatario = sql("select d.id from documents d where d.id = :id::uuid and " + CaixaDocumental.doCodigo("inbox").condicao(), ator)
                .param("id", id).query(String.class).optional().isPresent();
        if (!destinatario) {
            throw FalhaNegocio.acessoNegado("Somente destinatários autorizados podem dar ciência neste documento.");
        }
        record Identidade(String nomeUsuario, String nomeSetor, boolean apenasLeitura) {
        }
        Identidade identidade = sql("""
                select us.name as user_name, un.name as unit_name, un.read_only
                from users us inner join units un on un.id = :setor::uuid
                where us.id = :usuario::uuid and us.active and un.active
                """, ator)
                .query((l, n) -> new Identidade(l.getString("user_name"), l.getString("unit_name"), l.getBoolean("read_only")))
                .optional()
                .orElseThrow(() -> FalhaNegocio.acessoNegado("Usuário ou setor ativo não identificado."));
        if (identidade.apenasLeitura()) {
            throw FalhaNegocio.acessoNegado("O setor está em modo apenas leitura: os documentos recebidos podem ser consultados, mas não é possível registrar ciência.");
        }
        Instant cienteEm = Tempo.agora();
        Instant registrada = sql("""
                insert into document_acknowledgements (document_id, user_id, unit_id, user_name, unit_name, acknowledged_at)
                values (:id::uuid, :usuario::uuid, :setor::uuid, :nomeUsuario, :nomeSetor, :ciente)
                on conflict do nothing returning acknowledged_at
                """, ator)
                .param("id", id)
                .param("nomeUsuario", identidade.nomeUsuario())
                .param("nomeSetor", identidade.nomeSetor())
                .param("ciente", Tempo.sql(cienteEm))
                .query((l, n) -> ler(l, "acknowledged_at"))
                .optional().orElse(null);
        if (registrada != null) {
            auditoria.registrar(ator, "DOCUMENT_ACKNOWLEDGED", "document", id, Mapas.de("acknowledgedAt", Tempo.iso(registrada)));
            return new Cientificado(registrada);
        }
        return sql("select acknowledged_at from document_acknowledgements where document_id = :id::uuid and user_id = :usuario::uuid and unit_id = :setor::uuid", ator)
                .param("id", id)
                .query((l, n) -> new Cientificado(ler(l, "acknowledged_at")))
                .optional()
                .orElseThrow(() -> FalhaNegocio.conflito("Não foi possível registrar a ciência."));
    }

    @Override
    public Identificador criarResposta(String id, Ator ator) {
        return transacao.execute(estado -> {
            record Origem(String id, String tipoId, String numero, String assunto, String setorOrigemId, String nomeTipo) {
            }
            Origem origem = sql("""
                    select d.id, d.document_type_id, d.document_number, d.subject, d.origin_unit_id, dt.name as type_name
                    from documents d inner join document_types dt on dt.id = d.document_type_id and dt.active
                    where d.id = :id::uuid and """ + " " + CaixaDocumental.doCodigo("inbox").condicao(), ator)
                    .param("id", id)
                    .query((l, n) -> new Origem(l.getString("id"), l.getString("document_type_id"), l.getString("document_number"),
                            l.getString("subject"), l.getString("origin_unit_id"), l.getString("type_name")))
                    .optional()
                    .orElseThrow(() -> FalhaNegocio.acessoNegado("Somente destinatários autorizados podem responder a este documento."));
            String numero = origem.numero() == null ? "" : origem.numero();
            String assunto = Textos.aparar(("Resposta a " + origem.nomeTipo() + " " + numero + ": " + origem.assunto()).replaceAll("\\s+", " "));
            assunto = assunto.substring(0, Math.min(assunto.length(), 300));
            String novoId = sql("""
                    insert into documents (document_type_id, origin_unit_id, created_by_user_id, subject, access_level, send_to_all_units)
                    values (:tipo::uuid, :setor::uuid, :usuario::uuid, :assunto, 'INTERNAL', false) returning id
                    """, ator)
                    .param("tipo", origem.tipoId())
                    .param("assunto", assunto)
                    .query(String.class)
                    .single();
            String referencia = Textos.aparar(origem.nomeTipo() + " " + numero).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
            inserirVersao(novoId, 1, assunto, "<p>Em resposta ao documento <strong>" + referencia + "</strong>:</p><p><br></p>", ator);
            substituirDestinatarios(novoId, List.of(origem.setorOrigemId()));
            banco.sql("insert into document_relations (source_document_id, related_document_id, relation_type) values (:origem::uuid, :resposta::uuid, 'REPLY')")
                    .param("origem", origem.id())
                    .param("resposta", novoId)
                    .update();
            auditoria.registrar(ator, "DOCUMENT_REPLY_DRAFT_CREATED", "document", novoId, Mapas.de("sourceDocumentId", origem.id()));
            return new Identificador(novoId);
        });
    }

    // ---------------------------------------------------------------- anexos

    @Override
    public AnexoArmazenado obterAnexo(String id, Ator ator) {
        record Registro(String documentoId, AnexoArmazenado anexo) {
        }
        Registro registro = banco.sql("""
                select document_id, stored_file_name, original_name, mime_type, size_bytes from document_attachments where id = :id::uuid
                """).param("id", id)
                .query((l, n) -> new Registro(l.getString("document_id"), new AnexoArmazenado(l.getString("stored_file_name"),
                        l.getString("original_name"), l.getString("mime_type"), l.getLong("size_bytes"))))
                .optional()
                .orElseThrow(() -> FalhaNegocio.naoEncontrado("Anexo não encontrado."));
        // O acesso ao anexo segue exatamente o acesso ao documento.
        obterPorId(registro.documentoId(), ator);
        return registro.anexo();
    }

    // ---------------------------------------------------------------- validação pública

    @Override
    public ValidacaoAssinatura validarAssinatura(String codigo) {
        record Documento(String id, String tipoId, String numero, String retrato, String assunto, Instant prazo, boolean todos, String nivel,
                String origemId, String nomeTipo, String nomeSetor, String nomeSecretaria, Instant canceladoEm) {
        }
        record Assinatura(String codigo, String assinanteId, String nome, String cargo, String setor, Instant assinadoEm, Instant revogadoEm,
                String hash, String prova, String versaoId, String conteudo) {
        }
        Documento d = banco.sql("""
                select d.id, d.document_type_id, d.document_number, d.issued_snapshot::text as issued_snapshot, d.subject, d.deadline,
                       d.send_to_all_units, d.access_level::text as access_level, d.origin_unit_id, dt.name as type_name, u.name as unit_name,
                       s.name as secretariat_name, d.cancelled_at
                from document_signatures ds
                inner join documents d on ds.document_id = d.id
                inner join document_types dt on d.document_type_id = dt.id
                inner join units u on d.origin_unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                where ds.validation_code = :codigo limit 1
                """).param("codigo", codigo)
                .query((l, n) -> new Documento(l.getString("id"), l.getString("document_type_id"), l.getString("document_number"),
                        l.getString("issued_snapshot"), l.getString("subject"), ler(l, "deadline"), l.getBoolean("send_to_all_units"),
                        l.getString("access_level"), l.getString("origin_unit_id"), l.getString("type_name"), l.getString("unit_name"),
                        l.getString("secretariat_name"), ler(l, "cancelled_at")))
                .optional()
                .orElse(null);
        if (d == null) {
            return null;
        }
        // Todas as assinaturas do documento: o validador mostra cada assinante, e cada uma é conferida separadamente.
        List<Assinatura> assinaturas = banco.sql("""
                select ds.validation_code, ds.signer_user_id, ds.signer_name, ds.signer_job_title, su.name as signer_unit_name, ds.signed_at,
                       ds.revoked_at, ds.content_hash, ds.signature_proof, dv.id as version_id, dv.content
                from document_signatures ds
                inner join document_versions dv on ds.document_version_id = dv.id
                left join units su on ds.signer_unit_id = su.id
                where ds.document_id = :id::uuid
                order by ds.signed_at, ds.validation_code
                """).param("id", d.id())
                .query((l, n) -> new Assinatura(l.getString("validation_code"), l.getString("signer_user_id"), l.getString("signer_name"),
                        l.getString("signer_job_title"), l.getString("signer_unit_name"), ler(l, "signed_at"), ler(l, "revoked_at"),
                        l.getString("content_hash"), l.getString("signature_proof"), l.getString("version_id"), l.getString("content")))
                .list();
        List<String> destinatarios = banco.sql("select unit_id, user_id from document_recipients where document_id = :id::uuid").param("id", d.id())
                .query((l, n) -> l.getString("unit_id") + ":" + (l.getString("user_id") == null ? "" : l.getString("user_id"))).list();
        List<String> anexos = banco.sql("select id, sha256 from document_attachments where document_id = :id::uuid").param("id", d.id())
                .query((l, n) -> l.getString("id") + ":" + l.getString("sha256")).list();
        RetratoEmissao retrato = d.retrato() == null ? null : Json.ler(d.retrato(), RetratoEmissao.class);
        Map<String, String> setoresAssinantes = retrato == null || retrato.setoresAssinantes() == null ? Map.of() : retrato.setoresAssinantes();

        Assinatura consultada = null;
        boolean consultadaValida = false;
        List<AssinanteValidado> assinantes = new ArrayList<>();
        for (Assinatura a : assinaturas) {
            String hashAtual = IntegridadeAssinatura.hashConteudo(new ConteudoAssinado(d.id(), a.versaoId(), d.tipoId(), d.assunto(),
                    a.conteudo(), d.prazo(), d.todos(), destinatarios, anexos, d.nivel(), d.origemId()));
            String hashLegado = d.numero() == null ? null
                    : IntegridadeAssinatura.hashLegado(d.id(), a.versaoId(), d.assunto(), a.conteudo(), d.numero(), d.nivel(), d.origemId());
            String provaEsperada = IntegridadeAssinatura.prova(segredoAssinatura, a.hash(), a.assinanteId(), a.assinadoEm(), a.codigo());
            boolean integra = a.hash().equals(hashAtual) || a.hash().equals(hashLegado);
            // Documento cancelado: as assinaturas perdem a validade, ainda que o conteúdo permaneça íntegro.
            boolean valida = d.canceladoEm() == null && a.revogadoEm() == null && integra && IntegridadeAssinatura.provaConfere(a.prova(), provaEsperada);
            boolean atual = a.codigo().equals(codigo);
            if (atual) {
                consultada = a;
                consultadaValida = valida;
            }
            // Assinaturas revogadas não fazem parte do documento; só aparecem se for a própria assinatura consultada.
            if (a.revogadoEm() == null || atual) {
                assinantes.add(new AssinanteValidado(a.nome(), a.cargo(), setoresAssinantes.getOrDefault(a.codigo(), a.setor()), a.assinadoEm(), valida, atual));
            }
        }
        if (consultada == null) {
            return null;
        }
        return new ValidacaoAssinatura(consultadaValida, consultada.codigo(), d.numero(),
                retrato != null ? retrato.nomeTipo() : d.nomeTipo(),
                retrato != null ? retrato.nomeSecretariaOrigem() + " / " + retrato.nomeSetorOrigem() : d.nomeSecretaria() + " / " + d.nomeSetor(),
                consultada.nome(), consultada.cargo(), consultada.assinadoEm(), consultada.hash(), d.canceladoEm(), List.copyOf(assinantes));
    }

    // ---------------------------------------------------------------- listagem

    @Override
    public PaginaDocumentos listar(FiltrosListagem filtros, Ator ator) {
        CaixaDocumental caixa = CaixaDocumental.doCodigo(filtros.caixa());
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("usuario", ator.usuarioId());
        parametros.put("setor", ator.setorId());
        List<String> condicoes = new ArrayList<>();
        condicoes.add(caixa.condicao());
        Instant agora = Tempo.agora();
        if ("inbox".equals(filtros.caixa()) && filtros.atencao() != null) {
            parametros.put("agora", Tempo.sql(agora));
            parametros.put("limitePrazo", Tempo.sql(agora.plus(Duration.ofDays(7))));
            condicoes.add(switch (filtros.atencao()) {
                case "unread" -> NAO_VISTO;
                case "awaitingAcknowledgement" -> SEM_CIENCIA;
                case "dueSoon" -> SEM_CIENCIA + " and d.deadline >= :agora and d.deadline <= :limitePrazo";
                default -> SEM_CIENCIA + " and d.deadline <= :agora";
            });
        }
        if (filtros.busca() != null && !Textos.aparar(filtros.busca()).isEmpty()) {
            condicoes.add("(d.subject ilike :busca or d.document_number ilike :busca)");
            parametros.put("busca", PadraoBusca.contem(Textos.aparar(filtros.busca())));
        }
        if (filtros.buscaCorpo() != null && !Textos.aparar(filtros.buscaCorpo()).isEmpty()) {
            condicoes.add("exists (select 1 from document_versions v where v.document_id = d.id and v.content ilike :buscaCorpo "
                    + "and v.version_number = (select max(dv.version_number) from document_versions dv where dv.document_id = d.id))");
            parametros.put("buscaCorpo", PadraoBusca.contem(Textos.aparar(filtros.buscaCorpo())));
        }
        if (filtros.tipoDocumentalId() != null) {
            condicoes.add("d.document_type_id = :tipo::uuid");
            parametros.put("tipo", filtros.tipoDocumentalId());
        }
        if (filtros.setorOrigemId() != null) {
            condicoes.add("d.origin_unit_id = :origem::uuid");
            parametros.put("origem", filtros.setorOrigemId());
        }
        if (filtros.setorDestinoId() != null) {
            condicoes.add("exists (select 1 from document_recipients rf where rf.document_id = d.id and rf.unit_id = :destino::uuid)");
            parametros.put("destino", filtros.setorDestinoId());
        }
        if (filtros.dataInicial() != null) {
            condicoes.add(caixa.colunaData() + " >= :inicio");
            parametros.put("inicio", Tempo.sql(filtros.dataInicial()));
        }
        if (filtros.dataFinal() != null) {
            condicoes.add(caixa.colunaData() + " <= :fim");
            parametros.put("fim", Tempo.sql(filtros.dataFinal()));
        }
        String onde = condicoes.stream().map(condicao -> "(" + condicao + ")").collect(Collectors.joining(" and "));
        List<ItemListagem> itens = banco.sql("""
                select d.id, d.document_number, d.subject, d.status::text as status, d.access_level::text as access_level, dt.name as type_name,
                       u.name as unit_name, s.name as secretariat_name, coalesce(d.origin_acronym, u.acronym) as origin_acronym,
                       us.name as created_by_name, d.updated_at, d.sent_at, d.deadline,
                       (d.status = 'SENT' and exists (select 1 from document_recipients dr where dr.document_id = d.id
                           and (dr.user_id = :usuario::uuid or (dr.user_id is null and dr.unit_id = :setor::uuid)))) as is_recipient,
                       """ + VISTO + " as viewed, " + CIENTE + """
                        as acknowledged,
                       exists (select 1 from document_signatures ds where ds.document_id = d.id and ds.revoked_at is null) as signed,
                       exists (select 1 from document_signature_requests sr where sr.document_id = d.id and sr.status = 'PENDING') as pending_requests,
                       exists (select 1 from document_signature_requests sr where sr.document_id = d.id and sr.unit_id = :setor::uuid
                           and sr.status = 'PENDING') as requested_from_unit
                from documents d
                inner join document_types dt on d.document_type_id = dt.id
                inner join units u on d.origin_unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                inner join users us on d.created_by_user_id = us.id
                where """ + " " + onde + " order by d.updated_at desc limit :limite offset :deslocamento")
                .params(parametros)
                .param("limite", filtros.tamanhoPagina())
                .param("deslocamento", (filtros.pagina() - 1) * filtros.tamanhoPagina())
                .query((l, n) -> {
                    String status = l.getString("status");
                    Instant prazo = ler(l, "deadline");
                    String situacao = SituacaoDocumento.calcular(new SituacaoDocumento.Indicadores(status, prazo, l.getBoolean("is_recipient"),
                            l.getBoolean("viewed"), l.getBoolean("acknowledged"), l.getBoolean("signed"), l.getBoolean("pending_requests"),
                            l.getBoolean("requested_from_unit")), agora);
                    return new ItemListagem(l.getString("id"), l.getString("document_number"), l.getString("subject"), status,
                            l.getString("access_level"), l.getString("type_name"), l.getString("unit_name"), l.getString("secretariat_name"),
                            l.getString("origin_acronym"), l.getString("created_by_name"), ler(l, "updated_at"), ler(l, "sent_at"), prazo, situacao);
                })
                .list();
        long total = banco.sql("select count(*) from documents d inner join document_types dt on d.document_type_id = dt.id where " + onde)
                .params(parametros).query(Long.class).single();
        return new PaginaDocumentos(itens, total, filtros.pagina(), filtros.tamanhoPagina());
    }

    // ---------------------------------------------------------------- detalhe

    @Override
    public DetalheDocumento obterPorId(String id, Ator ator) {
        record Linha(String id, String tipoId, String numero, String assunto, String status, String nivel, Instant prazo, boolean todos,
                String origemId, String nomeSetor, String nomeSecretaria, String sigla, String elaboradorId, String nomeElaborador,
                String cargoElaborador, String nomeTipo, Instant enviadoEm, Instant atualizadoEm, String retrato, Instant canceladoEm,
                String nomeResponsavelCancelamento, String motivoCancelamento) {
        }
        Linha linha = sql("""
                select d.id, d.document_type_id, d.document_number, d.subject, d.status::text as status, d.access_level::text as access_level,
                       d.deadline, d.send_to_all_units, d.origin_unit_id, u.name as unit_name, s.name as secretariat_name,
                       coalesce(d.origin_acronym, u.acronym) as origin_acronym, d.created_by_user_id, us.name as created_by_name,
                       us.job_title as created_by_job_title, dt.name as type_name, d.sent_at, d.updated_at, d.issued_snapshot::text as issued_snapshot,
                       d.cancelled_at, d.cancellation_reason, cu.name as cancelled_by_name
                from documents d
                inner join document_types dt on d.document_type_id = dt.id
                inner join units u on d.origin_unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                inner join users us on d.created_by_user_id = us.id
                left join users cu on d.cancelled_by_user_id = cu.id
                where d.id = :id::uuid and """ + " " + CaixaDocumental.condicaoAcesso() + " limit 1", ator)
                .param("id", id)
                .query((l, n) -> new Linha(l.getString("id"), l.getString("document_type_id"), l.getString("document_number"), l.getString("subject"),
                        l.getString("status"), l.getString("access_level"), ler(l, "deadline"), l.getBoolean("send_to_all_units"),
                        l.getString("origin_unit_id"), l.getString("unit_name"), l.getString("secretariat_name"), l.getString("origin_acronym"),
                        l.getString("created_by_user_id"), l.getString("created_by_name"), l.getString("created_by_job_title"),
                        l.getString("type_name"), ler(l, "sent_at"), ler(l, "updated_at"), l.getString("issued_snapshot"), ler(l, "cancelled_at"),
                        l.getString("cancelled_by_name"), l.getString("cancellation_reason")))
                .optional()
                .orElseThrow(() -> FalhaNegocio.naoEncontrado(NAO_ENCONTRADO));
        if (SituacaoDocumento.registraVisualizacao(linha.status(), linha.origemId(), ator.setorId())) {
            registrarVisualizacao(id, ator);
        }
        record Versao(String conteudo, int numero) {
        }
        Versao versao = banco.sql("select content, version_number from document_versions where document_id = :id::uuid order by version_number desc limit 1")
                .param("id", id).query((l, n) -> new Versao(l.getString("content"), l.getInt("version_number"))).optional()
                .orElseThrow(() -> FalhaNegocio.conflito("Documento sem versão válida."));
        List<Destinatario> destinatarios = banco.sql("""
                select dr.unit_id, u.name as unit_name, s.name as secretariat_name, dr.user_id, us.name as user_name
                from document_recipients dr
                inner join units u on dr.unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                left join users us on dr.user_id = us.id
                where dr.document_id = :id::uuid
                order by s.name, u.name, us.name
                """).param("id", id)
                .query((l, n) -> new Destinatario(l.getString("unit_id"), l.getString("unit_name"), l.getString("secretariat_name"),
                        l.getString("user_id"), l.getString("user_name")))
                .list();
        record Assinatura(String assinanteId, String nome, String cargo, String setor, String codigo, Instant assinadoEm, Instant revogadoEm) {
        }
        List<Assinatura> assinaturas = banco.sql("""
                select ds.signer_user_id, ds.signer_name, ds.signer_job_title, u.name as unit_name, ds.validation_code, ds.signed_at, ds.revoked_at
                from document_signatures ds inner join units u on ds.signer_unit_id = u.id
                where ds.document_id = :id::uuid order by ds.signed_at
                """).param("id", id)
                .query((l, n) -> new Assinatura(l.getString("signer_user_id"), l.getString("signer_name"), l.getString("signer_job_title"),
                        l.getString("unit_name"), l.getString("validation_code"), ler(l, "signed_at"), ler(l, "revoked_at")))
                .list();
        List<Anexo> anexos = banco.sql("""
                select a.id, a.original_name, a.mime_type, a.size_bytes, a.sha256, us.name as uploaded_by_name, a.created_at
                from document_attachments a inner join users us on a.uploaded_by_user_id = us.id
                where a.document_id = :id::uuid order by a.created_at
                """).param("id", id)
                .query((l, n) -> new Anexo(l.getString("id"), l.getString("original_name"), l.getString("mime_type"), l.getLong("size_bytes"),
                        l.getString("sha256"), l.getString("uploaded_by_name"), ler(l, "created_at")))
                .list();
        List<Ciencia> ciencias = banco.sql("""
                select user_id, user_name, unit_name, acknowledged_at from document_acknowledgements where document_id = :id::uuid order by acknowledged_at
                """).param("id", id)
                .query((l, n) -> new Ciencia(l.getString("user_id"), l.getString("user_name"), l.getString("unit_name"), ler(l, "acknowledged_at")))
                .list();
        List<String> idsRespostas = banco.sql("select related_document_id from document_relations where source_document_id = :id::uuid and relation_type = 'REPLY'")
                .param("id", id).query(String.class).list();
        String idOrigem = banco.sql("select source_document_id from document_relations where related_document_id = :id::uuid and relation_type = 'REPLY' limit 1")
                .param("id", id).query(String.class).optional().orElse(null);
        List<SolicitacaoAssinatura> solicitacoes = banco.sql("""
                select sr.id, sr.unit_id, u.name as unit_name, s.name as secretariat_name, sr.status::text as status, sr.created_at, sr.completed_at,
                       ds.signer_name
                from document_signature_requests sr
                inner join units u on sr.unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                left join document_signatures ds on sr.signature_id = ds.id
                where sr.document_id = :id::uuid order by sr.created_at
                """).param("id", id)
                .query((l, n) -> new SolicitacaoAssinatura(l.getString("id"), l.getString("unit_id"), l.getString("unit_name"),
                        l.getString("secretariat_name"), l.getString("status"), ler(l, "created_at"), ler(l, "completed_at"), l.getString("signer_name")))
                .list();
        List<Resposta> respostas = idsRespostas.isEmpty() ? List.of() : sql("""
                select d.id, d.document_number, d.subject, d.status::text as status, d.sent_at from documents d
                where d.id::text in (:ids) and (d.status in ('SENT', 'CANCELLED') or (d.origin_unit_id = :setor::uuid and d.created_by_user_id = :usuario::uuid))
                order by d.created_at
                """, ator).param("ids", idsRespostas)
                .query((l, n) -> new Resposta(l.getString("id"), l.getString("document_number"), l.getString("subject"), l.getString("status"),
                        ler(l, "sent_at")))
                .list();
        Referencia respostaA = idOrigem == null ? null : banco.sql("select id, document_number, subject from documents where id = :id::uuid")
                .param("id", idOrigem)
                .query((l, n) -> new Referencia(l.getString("id"), l.getString("document_number"), l.getString("subject")))
                .optional().orElse(null);

        DocumentoEstado estado = DocumentoEstado.doCodigo(linha.status());
        boolean elaborador = estado.permiteEdicao() && linha.origemId().equals(ator.setorId()) && linha.elaboradorId().equals(ator.usuarioId());
        boolean assinadoPeloUsuario = assinaturas.stream().anyMatch(a -> a.assinanteId().equals(ator.usuarioId()) && a.revogadoEm() == null);
        boolean solicitacaoPendente = estado.permiteAssinatura()
                && solicitacoes.stream().anyMatch(s -> s.setorId().equals(ator.setorId()) && "PENDING".equals(s.status()));
        boolean destinatario = estado.recebidoPelosDestinatarios() && destinatarios.stream()
                .anyMatch(d -> ator.usuarioId().equals(d.usuarioId()) || (d.usuarioId() == null && d.setorId().equals(ator.setorId())));
        VisaoUsuario visao = new VisaoUsuario(elaborador, destinatario,
                estado.permiteAssinatura() && !assinadoPeloUsuario && (elaborador || solicitacaoPendente), assinadoPeloUsuario, solicitacaoPendente,
                estado.permiteCancelamento() && linha.origemId().equals(ator.setorId()));
        Cancelamento cancelamento = linha.canceladoEm() == null ? null
                : new Cancelamento(linha.canceladoEm(), linha.nomeResponsavelCancelamento(), linha.motivoCancelamento());
        // A lista completa de solicitações interessa apenas ao setor de origem; o setor convidado vê somente as assinaturas.
        List<SolicitacaoAssinatura> solicitacoesVisiveis = linha.origemId().equals(ator.setorId()) ? solicitacoes : List.of();

        // Documento enviado: nomes, cargos e instituição vêm do retrato gravado no envio, não da configuração atual.
        RetratoEmissao retrato = linha.retrato() == null ? null : Json.ler(linha.retrato(), RetratoEmissao.class);
        List<Destinatario> destinatariosExibidos = destinatarios;
        if (retrato != null) {
            Map<String, SetorRetratado> congelados = new LinkedHashMap<>();
            retrato.destinatarios().forEach(setor -> congelados.putIfAbsent(setor.setorId(), setor));
            destinatariosExibidos = destinatarios.stream().map(d -> {
                SetorRetratado congelado = congelados.get(d.setorId());
                return congelado == null ? d : new Destinatario(d.setorId(), congelado.nomeSetor(), congelado.nomeSecretaria(), d.usuarioId(), d.nomeUsuario());
            }).toList();
        }
        Map<String, String> setoresAssinantes = retrato == null || retrato.setoresAssinantes() == null ? Map.of() : retrato.setoresAssinantes();
        List<AssinaturaRegistrada> assinaturasExibidas = assinaturas.stream().map(a -> new AssinaturaRegistrada(a.nome(), a.cargo(),
                setoresAssinantes.getOrDefault(a.codigo(), a.setor()), a.codigo(), a.assinadoEm(), a.revogadoEm() == null)).toList();
        InstituicaoDocumento instituicaoRetratada = retrato == null ? null : completarEstado(retrato.instituicao());
        InstituicaoEmitida instituicaoEmitida = instituicaoRetratada == null ? null : new InstituicaoEmitida(instituicaoRetratada.razaoSocial(),
                instituicaoRetratada.cidade(), instituicaoRetratada.uf(), instituicaoRetratada.nomeEstado(), instituicaoRetratada.arquivoBrasao() != null);

        return new DetalheDocumento(linha.id(), linha.tipoId(), linha.numero(), linha.assunto(), ConteudoDocumento.sanitizar(versao.conteudo()),
                versao.numero(), linha.status(), linha.nivel(), linha.prazo(), linha.todos(), linha.origemId(),
                retrato != null ? retrato.nomeSetorOrigem() : linha.nomeSetor(),
                retrato != null ? retrato.nomeSecretariaOrigem() : linha.nomeSecretaria(),
                linha.sigla(), linha.elaboradorId(),
                retrato != null ? retrato.nomeElaborador() : linha.nomeElaborador(),
                retrato != null ? retrato.cargoElaborador() : linha.cargoElaborador(),
                retrato != null ? retrato.nomeTipo() : linha.nomeTipo(),
                linha.enviadoEm(), linha.atualizadoEm(), destinatariosExibidos, assinaturasExibidas, anexos, ciencias,
                ciencias.stream().anyMatch(c -> c.usuarioId().equals(ator.usuarioId())), respostas, respostaA, solicitacoesVisiveis, visao,
                instituicaoEmitida, cancelamento);
    }

    private void registrarVisualizacao(String documentoId, Ator ator) {
        record Identidade(String nomeUsuario, String nomeSetor) {
        }
        Identidade identidade = sql("select us.name as user_name, un.name as unit_name from users us inner join units un on un.id = :setor::uuid where us.id = :usuario::uuid", ator)
                .query((l, n) -> new Identidade(l.getString("user_name"), l.getString("unit_name"))).optional().orElse(null);
        if (identidade == null) {
            return;
        }
        Instant vistoEm = Tempo.agora();
        record Visualizacao(int contagem, Instant primeira) {
        }
        Visualizacao visualizacao = sql("""
                insert into document_views (document_id, user_id, unit_id, user_name, unit_name, first_viewed_at, last_viewed_at)
                values (:documento::uuid, :usuario::uuid, :setor::uuid, :nomeUsuario, :nomeSetor, :visto, :visto)
                on conflict (document_id, user_id, unit_id) do update set last_viewed_at = excluded.last_viewed_at,
                    view_count = document_views.view_count + 1
                returning view_count, first_viewed_at
                """, ator)
                .param("documento", documentoId)
                .param("nomeUsuario", identidade.nomeUsuario())
                .param("nomeSetor", identidade.nomeSetor())
                .param("visto", Tempo.sql(vistoEm))
                .query((l, n) -> new Visualizacao(l.getInt("view_count"), ler(l, "first_viewed_at")))
                .single();
        if (visualizacao.contagem() == 1) {
            auditoria.registrar(ator, "DOCUMENT_FIRST_VIEWED", "document", documentoId, Mapas.de("viewedAt", Tempo.iso(visualizacao.primeira())));
        }
    }

    // ---------------------------------------------------------------- painel e relatório

    private long contar(String condicao, Ator ator, Map<String, Object> extras) {
        return sql("select count(*) from documents d where " + condicao, ator).params(extras).query(Long.class).single();
    }

    @Override
    public Painel obterPainel(Ator ator) {
        String entrada = CaixaDocumental.doCodigo("inbox").condicao();
        String assinaturas = CaixaDocumental.doCodigo("signatures").condicao();
        Instant agora = Tempo.agora();
        Instant limite = agora.plus(Duration.ofDays(7));
        Map<String, Object> datas = Map.of("agora", Tempo.sql(agora), "limite", Tempo.sql(limite));
        String aguardandoCiencia = entrada + " and " + SEM_CIENCIA;
        long naoLidos = contar(entrada + " and " + NAO_VISTO, ator, Map.of());
        long aguardando = contar(aguardandoCiencia, ator, Map.of());
        long proximos = contar(aguardandoCiencia + " and d.deadline >= :agora and d.deadline <= :limite", ator, datas);
        long vencidos = contar(aguardandoCiencia + " and d.deadline <= :agora", ator, datas);
        long rascunhos = contar(CaixaDocumental.doCodigo("drafts").condicao(), ator, Map.of());
        long aguardandoAssinatura = contar(assinaturas, ator, Map.of());
        List<Recente> recentes = sql("""
                select d.id, d.document_number, d.subject, dt.name as type_name, u.name as unit_name, s.name as secretariat_name, d.sent_at, d.deadline,
                """ + VISTO + " as viewed, " + CIENTE + """
                 as acknowledged
                from documents d inner join document_types dt on d.document_type_id = dt.id inner join units u on d.origin_unit_id = u.id
                inner join secretariats s on u.secretariat_id = s.id
                where """ + " " + entrada + " order by d.sent_at desc limit 5", ator)
                .query((l, n) -> new Recente(l.getString("id"), l.getString("document_number"), l.getString("subject"), l.getString("type_name"),
                        l.getString("unit_name"), l.getString("secretariat_name"), ler(l, "sent_at"), ler(l, "deadline"), l.getBoolean("viewed"),
                        l.getBoolean("acknowledged")))
                .list();
        List<Notificacao> pendentesAssinatura = sql("""
                select d.id, d.document_number, d.subject, dt.name as type_name, u.name as unit_name, d.sent_at, d.deadline
                from documents d inner join document_types dt on d.document_type_id = dt.id inner join units u on d.origin_unit_id = u.id
                where """ + " " + assinaturas + " order by d.updated_at desc limit 5", ator)
                .query((l, n) -> new Notificacao(l.getString("id"), l.getString("document_number"), l.getString("subject"), l.getString("type_name"),
                        l.getString("unit_name"), ler(l, "sent_at"), ler(l, "deadline"), "SIGNATURE_REQUESTED"))
                .list();
        List<PrazoProximo> prazos = sql("""
                select d.id, d.document_number, d.subject, dt.name as type_name, u.name as unit_name, d.deadline
                from documents d inner join document_types dt on d.document_type_id = dt.id inner join units u on d.origin_unit_id = u.id
                where """ + " " + aguardandoCiencia + " and d.deadline is not null order by d.deadline asc limit 5", ator)
                .query((l, n) -> {
                    Instant prazo = ler(l, "deadline");
                    return new PrazoProximo(l.getString("id"), l.getString("document_number"), l.getString("subject"), l.getString("type_name"),
                            l.getString("unit_name"), prazo, prazo.isBefore(agora));
                })
                .list();
        List<AssinaturaPendente> assinaturasPendentes = pendentesAssinatura.stream()
                .map(item -> new AssinaturaPendente(item.id(), item.numero(), item.assunto(), item.nomeTipo(), item.nomeSetorOrigem())).toList();
        List<Notificacao> notificacoes = new ArrayList<>(pendentesAssinatura);
        for (Recente item : recentes) {
            String categoria = null;
            if (!item.ciente() && item.prazo() != null && item.prazo().isBefore(agora)) {
                categoria = "OVERDUE";
            } else if (!item.ciente() && item.prazo() != null && !item.prazo().isAfter(limite)) {
                categoria = "DUE_SOON";
            } else if (!item.visualizado()) {
                categoria = "UNREAD";
            }
            if (categoria != null) {
                notificacoes.add(new Notificacao(item.id(), item.numero(), item.assunto(), item.nomeTipo(), item.nomeSetorOrigem(), item.enviadoEm(),
                        item.prazo(), categoria));
            }
        }
        return new Painel(naoLidos, aguardando, proximos, vencidos, rascunhos, aguardandoAssinatura, prazos, assinaturasPendentes, recentes, notificacoes);
    }

    @Override
    public RelatorioOperacional obterRelatorioSetor(Instant inicio, Instant fim, Ator ator) {
        String recebidos = CaixaDocumental.doCodigo("inbox").condicao();
        String enviados = CaixaDocumental.doCodigo("sent").condicao();
        String periodo = "d.sent_at >= :inicio and d.sent_at <= :fim";
        Instant agora = Tempo.agora();
        Map<String, Object> datas = Map.of("inicio", Tempo.sql(inicio), "fim", Tempo.sql(fim), "agora", Tempo.sql(agora));
        long totalRecebidos = contar(recebidos + " and " + periodo, ator, datas);
        long totalEnviados = contar(enviados + " and " + periodo, ator, datas);
        long cientes = contar(recebidos + " and " + periodo + " and " + CIENTE, ator, datas);
        long pendentes = contar(recebidos + " and " + periodo + " and " + SEM_CIENCIA, ator, datas);
        long vencidos = contar(recebidos + " and " + periodo + " and " + SEM_CIENCIA + " and d.deadline <= :agora", ator, datas);
        List<Double> medias = sql("""
                select avg(extract(epoch from (ack.acknowledged_at - d.sent_at)) / 3600.0)
                from document_acknowledgements ack inner join documents d on ack.document_id = d.id
                where """ + " " + recebidos + " and " + periodo + " and ack.user_id = :usuario::uuid and ack.unit_id = :setor::uuid", ator)
                .params(datas)
                .query((l, n) -> l.getObject(1) == null ? null : ((Number) l.getObject(1)).doubleValue())
                .list();
        Double mediaHoras = medias.isEmpty() ? null : medias.get(0);
        Map<String, long[]> contagens = new LinkedHashMap<>();
        Map<String, String> nomes = new HashMap<>();
        for (String[] caixa : new String[][] { { recebidos, "0" }, { enviados, "1" } }) {
            int posicao = Integer.parseInt(caixa[1]);
            sql("""
                    select dt.id, dt.name, count(*) as total from documents d inner join document_types dt on d.document_type_id = dt.id
                    where """ + " " + caixa[0] + " and " + periodo + " group by dt.id, dt.name order by dt.name", ator)
                    .params(datas)
                    .query((l, n) -> {
                        String tipoId = l.getString("id");
                        nomes.put(tipoId, l.getString("name"));
                        contagens.computeIfAbsent(tipoId, chave -> new long[2])[posicao] = l.getLong("total");
                        return tipoId;
                    })
                    .list();
        }
        Collator ordem = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        List<MovimentoTipo> porTipo = contagens.entrySet().stream()
                .map(item -> new MovimentoTipo(item.getKey(), nomes.get(item.getKey()), item.getValue()[0], item.getValue()[1]))
                .sorted((a, b) -> ordem.compare(a.nomeTipo(), b.nomeTipo()))
                .toList();
        List<PendenciaCiencia> pendencias = sql("""
                select d.id, d.document_number, d.subject, dt.name as type_name, u.name as unit_name, d.sent_at, d.deadline
                from documents d inner join document_types dt on d.document_type_id = dt.id inner join units u on d.origin_unit_id = u.id
                where """ + " " + recebidos + " and " + periodo + " and " + SEM_CIENCIA + " order by d.deadline asc, d.sent_at desc limit 10", ator)
                .params(datas)
                .query((l, n) -> {
                    Instant prazo = ler(l, "deadline");
                    return new PendenciaCiencia(l.getString("id"), l.getString("document_number"), l.getString("subject"), l.getString("type_name"),
                            l.getString("unit_name"), ler(l, "sent_at"), prazo, prazo != null && prazo.isBefore(agora));
                })
                .list();
        return new RelatorioOperacional(new Periodo(inicio, fim),
                new TotaisRelatorio(totalRecebidos, totalEnviados, cientes, pendentes, vencidos, mediaHoras), porTipo, pendencias);
    }

    // ---------------------------------------------------------------- instituição

    @Override
    public InstituicaoDocumento obterInstituicaoDocumento(String id, Ator ator) {
        List<String> retratos = sql("select d.issued_snapshot::text from documents d where d.id = :id::uuid and " + CaixaDocumental.condicaoAcesso() + " limit 1", ator)
                .param("id", id)
                .query((l, n) -> l.getString(1))
                .list();
        if (retratos.isEmpty()) {
            throw FalhaNegocio.naoEncontrado(NAO_ENCONTRADO);
        }
        String retrato = retratos.get(0);
        return retrato == null ? instituicaoVigente() : completarEstado(Json.ler(retrato, RetratoEmissao.class).instituicao());
    }

    @Override
    public RodapeDocumento obterRodapeDocumento(String id, Ator ator) {
        record Linha(String retrato, String secretariaId) {
        }
        List<Linha> linhas = sql("""
                select d.issued_snapshot::text as retrato, u.secretariat_id from documents d inner join units u on u.id = d.origin_unit_id
                where d.id = :id::uuid and """ + CaixaDocumental.condicaoAcesso() + " limit 1", ator)
                .param("id", id)
                .query((l, n) -> new Linha(l.getString("retrato"), l.getString("secretariat_id")))
                .list();
        if (linhas.isEmpty()) {
            throw FalhaNegocio.naoEncontrado(NAO_ENCONTRADO);
        }
        Linha linha = linhas.get(0);
        RodapeDocumento congelado = linha.retrato() == null ? null : Json.ler(linha.retrato(), RetratoEmissao.class).rodape();
        // Documentos enviados antes da criação do rodapé não o têm no retrato: usam o endereço vigente.
        return congelado != null ? congelado : rodapeVigente(linha.secretariaId());
    }

    /** Endereço e telefone vigentes da secretaria, com o endereço e o telefone da prefeitura como alternativa. */
    private RodapeDocumento rodapeVigente(String secretariaId) {
        return banco.sql("""
                select s.street as s_street, s.number as s_number, s.complement as s_complement, s.district as s_district,
                       s.postal_code as s_postal_code, s.phone as s_phone,
                       i.street, i.number, i.complement, i.district, i.postal_code, i.phone, i.city, i.state
                from secretariats s left join institution_settings i on i.id = 'default'
                where s.id = :id::uuid
                """)
                .param("id", secretariaId)
                .query((l, n) -> RodapeDocumento.compor(
                        new RodapeDocumento.Endereco(l.getString("s_street"), l.getString("s_number"), l.getString("s_complement"),
                                l.getString("s_district"), l.getString("s_postal_code")),
                        l.getString("s_phone"),
                        new RodapeDocumento.Endereco(l.getString("street"), l.getString("number"), l.getString("complement"),
                                l.getString("district"), l.getString("postal_code")),
                        l.getString("phone"), l.getString("city"), l.getString("state")))
                .optional()
                .orElse(new RodapeDocumento(null, null));
    }

    /** Documentos enviados antes do campo Estado não o têm no retrato: usam o nome do Estado vigente (como o rodapé). */
    private InstituicaoDocumento completarEstado(InstituicaoDocumento retratada) {
        return retratada.nomeEstado() != null ? retratada : retratada.comEstadoPadrao(instituicaoVigente().nomeEstado());
    }

    private InstituicaoDocumento instituicaoVigente() {
        return banco.sql("select legal_name, city, state, crest_file_name, crest_mime_type, state_name from institution_settings where id = 'default'")
                .query((l, n) -> new InstituicaoDocumento(l.getString("legal_name"), l.getString("city"), l.getString("state"),
                        l.getString("crest_file_name"), l.getString("crest_mime_type"),
                        l.getString("state_name") != null ? l.getString("state_name") : InstituicaoDocumento.padrao().nomeEstado()))
                .optional()
                .orElse(InstituicaoDocumento.padrao());
    }
}
