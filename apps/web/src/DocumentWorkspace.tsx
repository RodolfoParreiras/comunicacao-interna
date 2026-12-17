import { type FormEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { SearchSelect } from './SearchSelect';
import { applyInlineStyles } from './inline-styles';
import { RichTextEditor } from './RichTextEditor';
import { ConfirmationDialog } from './ConfirmationDialog';
import { SignaturePasswordDialog } from './SignaturePasswordDialog';
import { CancelDocumentDialog } from './CancelDocumentDialog';
import { PageHeader } from './ui';
import { api, apiBase, errorText, isAbort, notifyChange } from './api';

// Opções (tipos e setores) mudam raramente: um minuto de cache evita repetir a consulta a cada tela ou modal.
const optionsCacheMs = 60_000;
const loadOptions = () => api<Options>('/v1/documents/options', { cacheMs: optionsCacheMs });
export type DocumentBox = 'inbox' | 'sent' | 'drafts' | 'signatures' | 'cancelled' | 'all';
// Caixas cujo filtro de setor é a origem do documento (nas demais, o destinatário).
const filtersByOrigin = (box: DocumentBox) => box === 'inbox' || box === 'signatures' || box === 'cancelled' || box === 'all';
export type DocumentSituation = 'UNREAD' | 'ACKNOWLEDGEMENT_PENDING' | 'OVERDUE' | 'ACKNOWLEDGED' | 'SENT' | 'DRAFT' | 'SIGNED' | 'AWAITING_SIGNATURES' | 'SIGNATURE_REQUESTED' | 'CANCELLED';
const situations: Record<DocumentSituation, { label: string; tone: string }> = {
  UNREAD: { label: 'Não lido', tone: 'info' }, ACKNOWLEDGEMENT_PENDING: { label: 'Ciência pendente', tone: 'warning' }, OVERDUE: { label: 'Prazo vencido', tone: 'danger' }, ACKNOWLEDGED: { label: 'Ciente', tone: 'success' },
  SENT: { label: 'Enviado', tone: 'neutral' }, DRAFT: { label: 'Rascunho', tone: 'neutral' }, SIGNED: { label: 'Assinado', tone: 'success' }, AWAITING_SIGNATURES: { label: 'Aguardando assinaturas', tone: 'sign' }, SIGNATURE_REQUESTED: { label: 'Aguardando sua assinatura', tone: 'sign' },
  CANCELLED: { label: 'Cancelado', tone: 'danger' },
};
export function SituationChip({ situation }: { situation: DocumentSituation }) {
  const item = situations[situation];
  return <span className={`status-chip ${item.tone}`}>{item.label}</span>;
}
export type DocumentQuickFilter = 'unread' | 'awaitingAcknowledgement' | 'dueSoon' | 'overdue';
type Options = { documentTypes: Array<{ id: string; name: string; templateBody: string | null }>; units: Array<{ id: string; name: string; secretariatName: string; readOnly?: boolean }> };
type DocumentDetail = {
  id: string; documentTypeId: string; documentNumber: string | null; subject: string; content: string; versionNumber: number;
  status: 'DRAFT' | 'SENT' | 'CANCELLED' | 'ARCHIVED'; deadline: string | null; sendToAllUnits: boolean;
  originUnitName: string; originSecretariatName: string; originAcronym: string | null; createdByName: string; createdByJobTitle: string | null; typeName: string; sentAt: string | null; updatedAt: string;
  recipients: Array<{ unitId: string; unitName: string; secretariatName: string; userId: string | null; userName: string | null }>;
  signatures: Array<{ signerName: string; signerJobTitle: string; signerUnitName: string; validationCode: string; signedAt: string; valid: boolean }>;
  attachments: Array<{ id: string; originalName: string; mimeType: string; sizeBytes: number; sha256: string; uploadedByName: string; createdAt: string }>;
  acknowledgements: Array<{ userId: string; userName: string; unitName: string; acknowledgedAt: string }>;
  acknowledgedByCurrentUser: boolean;
  replies: Array<{ id: string; documentNumber: string | null; subject: string; status: 'DRAFT' | 'SENT' | 'CANCELLED' | 'ARCHIVED'; sentAt: string | null }>;
  replyTo: { id: string; documentNumber: string | null; subject: string } | null;
  signatureRequests: Array<{ id: string; unitId: string; unitName: string; secretariatName: string; status: 'PENDING' | 'SIGNED' | 'CANCELLED'; requestedAt: string; completedAt: string | null; signerName: string | null }>;
  viewer: { isAuthor: boolean; isRecipient: boolean; canSign: boolean; signedByCurrentUser: boolean; pendingSignatureRequest: boolean; canCancel: boolean };
  cancellation: { cancelledAt: string; cancelledByName: string | null; reason: string } | null;
  issuedInstitution: { legalName: string; city: string; state: string; hasCrest: boolean } | null;
};
type ListResult = { items: Array<{ id: string; documentNumber: string | null; subject: string; status: string; typeName: string; originUnitName: string; originSecretariatName: string; originAcronym: string | null; createdByName: string; updatedAt: string; sentAt: string | null; deadline: string | null; situation: DocumentSituation }>; total: number; page: number; pageSize: number };
type DocumentFilters = { query: string; bodyQuery: string; dateFrom: string; dateTo: string; documentTypeId: string; unitId: string; attention: '' | DocumentQuickFilter };

const emptyDocumentFilters: DocumentFilters = { query: '', bodyQuery: '', dateFrom: '', dateTo: '', documentTypeId: '', unitId: '', attention: '' };

const boxLabels: Record<DocumentBox, string> = { inbox: 'Recebidos', sent: 'Enviados', drafts: 'Rascunhos', signatures: 'Para assinar', cancelled: 'Cancelados', all: 'Resultados da busca' };
const boxDescriptions: Record<DocumentBox, string> = { inbox: 'Documentos enviados ao setor ativo por outros setores.', sent: 'Documentos assinados e enviados pelo setor ativo.', drafts: 'Rascunhos do setor ativo ainda não enviados.', signatures: 'Rascunhos de outros setores que aguardam a assinatura do setor ativo.', cancelled: 'Documentos enviados ou recebidos pelo setor ativo que foram cancelados. Continuam disponíveis para consulta.', all: 'Documentos de todas as caixas do setor ativo que correspondem à busca.' };
const quickFilters: Array<['' | DocumentQuickFilter, string]> = [['', 'Todos'], ['unread', 'Não lidos'], ['awaitingAcknowledgement', 'Ciência pendente'], ['dueSoon', 'Prazo próximo'], ['overdue', 'Vencidos']];
const requestStatusLabels = { PENDING: 'Aguardando assinatura', SIGNED: 'Assinado', CANCELLED: 'Cancelada' } as const;
const failure = 'Não foi possível concluir a operação.';
function formatBytes(bytes: number) { return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / (1024 * 1024)).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`; }

function OfficialDocumentPreview({ detail, branding: currentBranding }: { detail: DocumentDetail; branding: { legalName: string; crestUrl: string | null } }) {
  // Documento enviado exibe a instituição e o brasão registrados no envio; rascunho usa a configuração vigente.
  const branding = detail.issuedInstitution ? { legalName: detail.issuedInstitution.legalName, crestUrl: detail.issuedInstitution.hasCrest ? `${apiBase}/v1/documents/${detail.id}/crest` : null } : currentBranding;
  const contentRef = useRef<HTMLElement>(null);
  // Reaplica depois de toda renderização: o React pode recriar o conteúdo (ex.: ao recarregar o documento após cancelar)
  // mesmo sem mudança no HTML, e os estilos aplicados pelo CSSOM se perderiam. A operação é idempotente e barata.
  useEffect(() => applyInlineStyles(contentRef.current));
  const place = detail.issuedInstitution ? `${detail.issuedInstitution.city.toUpperCase()} - ${detail.issuedInstitution.state.toUpperCase()}` : 'PARAÍBA DO SUL - RJ';
  const date = new Date(detail.sentAt ?? detail.updatedAt).toLocaleDateString('pt-BR', { day: '2-digit', month: 'long', year: 'numeric' });
  const recipients = detail.sendToAllUnits && detail.recipients.length === 0 ? 'Todos os setores ativos, exceto o setor de origem' : detail.recipients.map((recipient) => recipient.unitName).join('; ');
  const primarySignature = (detail.status === 'SENT' || detail.status === 'CANCELLED') && detail.documentNumber ? detail.signatures.find((signature) => signature.valid) : undefined;
  const validationUrl = primarySignature ? `${window.location.origin}/#validar/${primarySignature.validationCode}` : '';
  return <article className={`official-document-preview${detail.cancellation ? ' cancelled' : ''}`}>
    <header><div className="official-preview-brand">{branding.crestUrl ? <img src={branding.crestUrl} alt="Brasão institucional" /> : <span>PS</span>}<div><strong>{branding.legalName.toUpperCase()}</strong><b>{detail.originSecretariatName.toUpperCase()}</b><small>{detail.originUnitName.toUpperCase()}</small></div></div></header>
    <div className="official-preview-identifier"><strong>{detail.typeName.toUpperCase()} - Nº {detail.documentNumber ?? 'RASCUNHO'}{detail.originAcronym ? `  ${detail.originAcronym}` : ''}</strong><b>{place}, {date}.</b></div>
    <p>Destinatário(s): <strong>{recipients}</strong></p><p>Assunto: <strong>{detail.subject}</strong></p>
    <section ref={contentRef} className="official-preview-content" dangerouslySetInnerHTML={{ __html: detail.content }} />
    {detail.signatures.filter((signature) => signature.valid).map((signature) => <div className="official-preview-signature" key={signature.validationCode}><strong>{signature.signerName}</strong><span>{signature.signerJobTitle}</span><span className="official-preview-signature-unit">{signature.signerUnitName}</span><small>Assinado eletronicamente em {new Date(signature.signedAt).toLocaleString('pt-BR')}</small></div>)}
    <p className="official-preview-author">Elaborado por: {detail.createdByName}{detail.createdByJobTitle ? ` - ${detail.createdByJobTitle}` : ''}</p>
    {detail.attachments.length > 0 && <p className="official-preview-attachments"><strong>Anexos:</strong> {detail.attachments.length} arquivo(s)</p>}
    {primarySignature && <section className="official-preview-verification" aria-label="Validação de autenticidade"><img src={`${apiBase}/v1/document-validation/${primarySignature.validationCode}/qr`} alt="QR Code para validar a autenticidade do documento" /><div><strong>Código de autenticidade: {primarySignature.validationCode}</strong><span>A autenticidade e a integridade deste documento podem ser verificadas pelo QR Code ou pelo validador público do sistema.</span><a href={validationUrl} target="_blank" rel="noreferrer">{validationUrl}</a></div></section>}
  </article>;
}

function DocumentEditor({ documentId, onComplete, onCancel }: { documentId: string | undefined; onComplete: (id: string) => void; onCancel?: () => void }) {
  const [options, setOptions] = useState<Options | null>(null);
  const [subject, setSubject] = useState(''); const [content, setContent] = useState(''); const [typeId, setTypeId] = useState(''); const [deadline, setDeadline] = useState('');
  const [recipientUnitIds, setRecipientUnitIds] = useState<string[]>([]); const [sendToAllUnits, setSendToAllUnits] = useState(false); const [message, setMessage] = useState(''); const [saving, setSaving] = useState(false);
  useEffect(() => {
    void Promise.all([
      loadOptions(),
      documentId ? api<DocumentDetail>(`/v1/documents/${documentId}`) : Promise.resolve(null),
    ]).then(([loadedOptions, detail]) => {
      setOptions(loadedOptions);
      if (detail) {
        setSubject(detail.subject); setContent(detail.content); setTypeId(detail.documentTypeId); setDeadline(detail.deadline ? new Date(detail.deadline).toISOString().slice(0, 16) : '');
        setSendToAllUnits(detail.sendToAllUnits); setRecipientUnitIds(detail.sendToAllUnits ? [] : detail.recipients.map((recipient) => recipient.unitId));
      } else if (loadedOptions.documentTypes[0]) { setTypeId(loadedOptions.documentTypes[0].id); setContent(loadedOptions.documentTypes[0].templateBody ?? ''); }
    }).catch((error: unknown) => setMessage(errorText(error, 'Falha ao carregar o formulário.')));
  }, [documentId]);
  const selectedType = options?.documentTypes.find((type) => type.id === typeId);
  const selectedUnits = recipientUnitIds.map((id) => options?.units.find((unit) => unit.id === id)).filter((unit): unit is Options['units'][number] => Boolean(unit));
  const availableUnits = options?.units.filter((unit) => !unit.readOnly && !recipientUnitIds.includes(unit.id)) ?? [];
  async function save(event: FormEvent) {
    event.preventDefault(); setMessage(''); setSaving(true);
    if (!/<img\b/i.test(content) && !content.replace(/<[^>]*>/g, '').replace(/&nbsp;/gi, ' ').trim()) { setMessage('Informe o conteúdo do documento antes de salvar.'); setSaving(false); return; }
    if (!sendToAllUnits && recipientUnitIds.length === 0) { setMessage('Selecione ao menos um setor destinatário ou marque o envio para todos os setores.'); setSaving(false); return; }
    const payload = { documentTypeId: typeId, subject, content, deadline: deadline ? new Date(deadline).toISOString() : null, sendToAllUnits, recipients: sendToAllUnits ? [] : recipientUnitIds.map((unitId) => ({ unitId })) };
    try {
      const created = await api<{ id: string } | undefined>(`/v1/documents${documentId ? `/${documentId}` : ''}`, { method: documentId ? 'PUT' : 'POST', body: payload });
      notifyChange('documents'); setSaving(false); onComplete(documentId ?? created?.id ?? '');
    } catch (error) { setMessage(errorText(error, failure)); setSaving(false); }
  }
  if (!options) return <section className="document-panel"><p>{message || 'Carregando formulário…'}</p></section>;
  return <form className="document-editor" onSubmit={save}>
    <div className="document-form-grid document-metadata-grid">
      <label>Tipo documental<SearchSelect required value={typeId} placeholder="Digite para buscar o tipo" options={options.documentTypes.map((type) => ({ value: type.id, label: type.name }))} onChange={(next) => { setTypeId(next); if (!documentId && !content.trim()) setContent(options.documentTypes.find((type) => type.id === next)?.templateBody ?? ''); }} /></label>
      <label>Prazo (opcional)<input type="datetime-local" value={deadline} onChange={(event) => setDeadline(event.target.value)} /></label>
      <label className="span-two">Assunto<input required minLength={3} maxLength={300} value={subject} onChange={(event) => setSubject(event.target.value)} /></label>
      <label className="span-two">Destinatários<SearchSelect clearOnSelect disabled={sendToAllUnits || availableUnits.length === 0} placeholder={sendToAllUnits ? 'Todos os setores selecionados' : availableUnits.length ? 'Digite para buscar e adicionar setores destinatários' : 'Todos os setores já foram adicionados'} options={availableUnits.map((unit) => ({ value: unit.id, label: unit.name, hint: unit.secretariatName }))} onChange={(unitId) => setRecipientUnitIds((current) => current.includes(unitId) ? current : [...current, unitId])} /></label>
      {!sendToAllUnits && <div className="span-two recipient-chips" aria-live="polite">{selectedUnits.length ? <><span>{selectedUnits.length} setor(es) destinatário(s)</span><ul>{selectedUnits.map((unit) => <li key={unit.id} className="chip" title={`${unit.secretariatName} / ${unit.name}`}><span>{unit.name}</span><button type="button" className="chip-remove" aria-label={`Remover ${unit.name}`} title="Remover" onClick={() => setRecipientUnitIds((current) => current.filter((id) => id !== unit.id))}><svg aria-hidden="true" viewBox="0 0 12 12"><path d="M3 3l6 6M9 3l-6 6" /></svg></button></li>)}</ul></> : <span>Nenhum setor destinatário selecionado.</span>}</div>}
      <label className="span-two document-all-units"><input type="checkbox" checked={sendToAllUnits} onChange={(event) => { setSendToAllUnits(event.target.checked); if (event.target.checked) setRecipientUnitIds([]); }} /><span><strong>Enviar para todos os setores</strong><small>Inclui todos os setores ativos, exceto o setor de origem.</small></span></label>
      <div className="span-two rich-field"><span>Conteúdo</span><RichTextEditor value={content} onChange={setContent} /><small>{selectedType?.templateBody ? 'O modelo do tipo documental pode ser editado livremente.' : 'Use a barra de ferramentas para formatar o documento.'}</small></div>
    </div>
    {message && <p className="form-error" role="alert">{message}</p>}
    <div className="document-actions">{onCancel && <button type="button" className="secondary-action" onClick={onCancel}>Cancelar</button>}<button type="submit" disabled={saving || options.documentTypes.length === 0}>{saving ? 'Salvando…' : documentId ? 'Salvar nova versão' : 'Salvar rascunho'}</button></div>
  </form>;
}

export function NewDocument({ documentId, onSaved }: { documentId: string | undefined; onSaved: (id: string) => void }) {
  return <section className="document-workspace"><PageHeader section="Documentos" title={documentId ? 'Editar rascunho de resposta' : 'Novo documento'} description={documentId ? 'Revise o conteúdo da resposta antes de assinar e enviar.' : 'Salve, revise e assine o rascunho antes do envio e da numeração oficial.'} /><DocumentEditor documentId={documentId} onComplete={onSaved} /></section>;
}

export function Documents({ box, quickFilter, searchQuery, searchKey, openDocumentId, onBoxChange, onEditDraft, canSign, canRespond, canCancel = false, readOnly = false, branding }: { box: DocumentBox; quickFilter: DocumentQuickFilter | undefined; searchQuery?: string; searchKey?: number; openDocumentId: string | undefined; onBoxChange: (box: DocumentBox) => void; onEditDraft: (id: string) => void; canSign: boolean; canRespond: boolean; canCancel?: boolean; readOnly?: boolean; branding: { legalName: string; crestUrl: string | null } }) {
  const initialFilters = (): DocumentFilters => ({ ...emptyDocumentFilters, attention: box === 'inbox' ? (quickFilter ?? '') : '', query: box === 'all' ? (searchQuery ?? '') : '' });
  const [filters, setFilters] = useState<DocumentFilters>(initialFilters); const [appliedFilters, setAppliedFilters] = useState<DocumentFilters>(initialFilters); const firstRender = useRef(true); const [filterOptions, setFilterOptions] = useState<Options>({ documentTypes: [], units: [] });
  const [page, setPage] = useState(1); const [result, setResult] = useState<ListResult | null>(null); const [selected, setSelected] = useState<DocumentDetail | null>(null); const [editing, setEditing] = useState(false); const [message, setMessage] = useState(''); const [reload, setReload] = useState(0);
  const [confirmation, setConfirmation] = useState<'send' | 'sign' | 'acknowledge' | 'reply' | 'cancel' | null>(null); const [cancelError, setCancelError] = useState(''); const [confirming, setConfirming] = useState(false);
  const [signaturePassword, setSignaturePassword] = useState(''); const [signatureError, setSignatureError] = useState('');
  const [requestUnitIds, setRequestUnitIds] = useState<string[]>([]); const openedId = useRef<string | null>(null); const [requestingSignature, setRequestingSignature] = useState(false);
  useEffect(() => { void loadOptions().then(setFilterOptions).catch((error: unknown) => setMessage(errorText(error, 'Falha ao carregar opções de pesquisa.'))); }, []);
  // Na montagem os filtros já nascem corretos; o efeito só reage a mudanças posteriores, evitando uma consulta duplicada.
  useEffect(() => { if (firstRender.current) { firstRender.current = false; return; } const next = { ...emptyDocumentFilters, attention: box === 'inbox' ? (quickFilter ?? '') : '', query: box === 'all' ? (searchQuery ?? '') : '' } satisfies DocumentFilters; setPage(1); setFilters(next); setAppliedFilters(next); setSelected(null); setMoreFilters(false); }, [box, quickFilter, searchQuery, searchKey]);
  const [moreFilters, setMoreFilters] = useState(false);
  function applyQuickFilter(value: '' | DocumentQuickFilter) { const next = { ...filters, attention: value }; setFilters(next); setAppliedFilters(next); setPage(1); }
  useEffect(() => { const controller = new AbortController(); const params = new URLSearchParams({ box, page: String(page), pageSize: '10' }); Object.entries(appliedFilters).forEach(([key, value]) => { if (!value) return; params.set(key === 'unitId' ? (filtersByOrigin(box) ? 'originUnitId' : 'recipientUnitId') : key, value); }); void api<ListResult>(`/v1/documents?${params}`, { signal: controller.signal }).then(setResult).catch((error: unknown) => { if (!isAbort(error)) setMessage(errorText(error, 'Falha ao carregar documentos.')); }); return () => controller.abort(); }, [box, appliedFilters, page, reload]);
  function updateFilter(field: keyof DocumentFilters, value: string) { setFilters((current) => ({ ...current, [field]: value })); }
  function search(event: FormEvent) { event.preventDefault(); setPage(1); setAppliedFilters({ ...filters }); }
  function clearFilters() { setFilters(emptyDocumentFilters); setAppliedFilters(emptyDocumentFilters); setPage(1); }
  // Atualiza a situação exibida na lista sem consultá-la de novo.
  const patchSituation = useCallback((id: string, next: (current: DocumentSituation) => DocumentSituation) => setResult((current) => current ? { ...current, items: current.items.map((item) => item.id === id ? { ...item, situation: next(item.situation) } : item) } : current), []);
  const open = useCallback(async (id: string) => { setRequestUnitIds((current) => current.length && openedId.current !== id ? [] : current); openedId.current = id;
    try {
      const detail = await api<DocumentDetail>(`/v1/documents/${id}`);
      setSelected(detail); setEditing(false);
      // A primeira visualização de um recebido muda apenas "Não lido" para "Ciência pendente".
      if (detail.viewer.isRecipient) { patchSituation(id, (situation) => situation === 'UNREAD' ? 'ACKNOWLEDGEMENT_PENDING' : situation); notifyChange('documents'); }
    } catch (error) { setMessage(errorText(error, failure)); }
  }, [patchSituation]);
  useEffect(() => { if (openDocumentId) void open(openDocumentId); }, [openDocumentId, open]);
  function changed() { notifyChange('documents'); setReload((value) => value + 1); }
  async function send() { if (!selected) return; let sent: { documentNumber: string }; try { sent = await api<{ documentNumber: string }>(`/v1/documents/${selected.id}/send`, { method: 'POST' }); } catch (error) { setMessage(errorText(error, failure)); return; } notifyChange('documents'); setMessage(`Documento ${sent.documentNumber} enviado com sucesso.`); setSelected(null); onBoxChange('sent'); setReload((value) => value + 1); }
  async function sign(password: string) { if (!selected) return false; try { await api(`/v1/documents/${selected.id}/sign`, { method: 'POST', body: { password } }); } catch (error) { setSignatureError(errorText(error, failure)); return false; } const signedAsAuthor = selected.viewer.isAuthor; const pendingRequests = selected.signatureRequests.filter((request) => request.status === 'PENDING').length; await open(selected.id); changed(); setMessage(!signedAsAuthor ? 'Assinatura do setor registrada. O documento retorna ao setor de origem para envio.' : pendingRequests > 0 ? 'Documento assinado e bloqueado para edição. O envio será liberado quando os setores convidados assinarem.' : 'Documento assinado. Agora ele está bloqueado e pode ser enviado.'); return true; }
  async function requestSignature() {
    if (!selected || requestUnitIds.length === 0) return;
    setRequestingSignature(true); setMessage('');
    try {
      await api(`/v1/documents/${selected.id}/signature-requests`, { method: 'POST', body: { unitIds: requestUnitIds } });
      changed();
      const total = requestUnitIds.length;
      const unit = filterOptions.units.find((item) => item.id === requestUnitIds[0]);
      setRequestUnitIds([]); await open(selected.id);
      setMessage(total === 1 ? `Assinatura solicitada ao setor ${unit ? `${unit.secretariatName} / ${unit.name}` : 'selecionado'}.` : `Assinatura solicitada a ${total} setores.`);
    } catch (error) { setMessage(errorText(error, failure)); } finally { setRequestingSignature(false); }
  }
  async function cancelSignatureRequest(requestId: string) {
    if (!selected) return;
    try { await api(`/v1/documents/${selected.id}/signature-requests/${requestId}/cancel`, { method: 'POST' }); } catch (error) { setMessage(errorText(error, failure)); return; }
    changed(); await open(selected.id); setMessage('Solicitação de assinatura cancelada.');
  }
  async function acknowledge() { if (!selected || selected.acknowledgedByCurrentUser) return; try { await api(`/v1/documents/${selected.id}/acknowledge`, { method: 'POST' }); } catch (error) { setMessage(errorText(error, failure)); return; } patchSituation(selected.id, () => 'ACKNOWLEDGED'); notifyChange('documents'); await open(selected.id); setMessage('Ciência registrada com sucesso.'); }
  async function replyToDocument() { if (!selected) return; let draft: { id: string }; try { draft = await api<{ id: string }>(`/v1/documents/${selected.id}/reply`, { method: 'POST' }); } catch (error) { setMessage(errorText(error, failure)); return; } notifyChange('documents'); setSelected(null); onEditDraft(draft.id); }
  async function cancelDocument(reason: string, password: string) {
    if (!selected) return;
    const label = selected.documentNumber ? `Documento ${selected.documentNumber}` : 'Documento';
    setConfirming(true); setCancelError('');
    try { await api(`/v1/documents/${selected.id}/cancel`, { method: 'POST', body: { reason, password } }); }
    catch (error) { setCancelError(errorText(error, failure)); setConfirming(false); return; }
    setConfirming(false); setConfirmation(null);
    patchSituation(selected.id, () => 'CANCELLED'); changed(); await open(selected.id);
    setMessage(`${label} cancelado. Ele continua disponível em Cancelados.`);
  }
  async function confirmAction() { if (!confirmation || confirmation === 'sign' || confirmation === 'cancel') return; setConfirming(true); try { if (confirmation === 'send') await send(); else if (confirmation === 'acknowledge') await acknowledge(); else await replyToDocument(); setConfirmation(null); } finally { setConfirming(false); } }
  async function confirmSignature() { setConfirming(true); setSignatureError(''); try { if (await sign(signaturePassword)) { setConfirmation(null); setSignaturePassword(''); } } finally { setConfirming(false); } }
  function closeConfirmation() { if (confirming) return; setConfirmation(null); setSignaturePassword(''); setSignatureError(''); setCancelError(''); }
  function printDocument() {
    if (!selected) return;
    const popup = window.open(`${apiBase}/v1/documents/${selected.id}/pdf?print=1`, '_blank');
    if (!popup) { setMessage('O navegador bloqueou a janela de impressão. Permita pop-ups para este sistema e tente novamente.'); return; }
    popup.opener = null;
    popup.addEventListener('load', () => window.setTimeout(() => { popup.focus(); popup.print(); }, 350), { once: true });
  }
  function closeDocument() { setSelected(null); setEditing(false); onBoxChange(box); }
  const pageCount = useMemo(() => Math.max(1, Math.ceil((result?.total ?? 0) / 10)), [result]); const signed = selected?.signatures.some((signature) => signature.valid) ?? false;
  const pendingRequestCount = selected?.signatureRequests.filter((request) => request.status === 'PENDING').length ?? 0;
  const requestableUnits = filterOptions.units.filter((unit) => !unit.readOnly && !selected?.signatureRequests.some((request) => request.unitId === unit.id && request.status !== 'CANCELLED'));
  const sendBlockedReason = !signed ? 'Assine o documento antes de enviar.' : pendingRequestCount > 0 ? 'Aguarde as assinaturas solicitadas ou cancele as solicitações pendentes.' : undefined;
  return <section className="document-workspace"><PageHeader section="Documentos" title={boxLabels[box]} description={box === 'all' && searchQuery ? <>Resultados para <strong>“{searchQuery}”</strong> em todas as caixas do setor ativo.</> : boxDescriptions[box]} />
    {message && <p className="admin-message">{message}</p>}
    <section className="panel records-panel tabular-records">{box === 'inbox' && <div className="quick-filters" role="group" aria-label="Situação dos recebidos">{quickFilters.map(([value, label]) => <button type="button" key={label} aria-pressed={filters.attention === value} onClick={() => applyQuickFilter(value)}>{label}</button>)}</div>}<form className="document-filters" onSubmit={search}><label>Número ou assunto<input value={filters.query} onChange={(event) => updateFilter('query', event.target.value)} placeholder="Digite o número ou assunto" /></label><label>Tipo documental<SearchSelect value={filters.documentTypeId} options={[{ value: '', label: 'Todos os tipos' }, ...filterOptions.documentTypes.map((type) => ({ value: type.id, label: type.name }))]} onChange={(next) => updateFilter('documentTypeId', next)} /></label><label>{filtersByOrigin(box) ? 'Origem' : 'Destinatário'}<SearchSelect value={filters.unitId} options={[{ value: '', label: filtersByOrigin(box) ? 'Todas as origens' : 'Todos os destinatários' }, ...filterOptions.units.map((unit) => ({ value: unit.id, label: unit.name, hint: unit.secretariatName }))]} onChange={(next) => updateFilter('unitId', next)} /></label><div className="document-filter-actions"><button type="button" className="secondary-action" aria-expanded={moreFilters} onClick={() => setMoreFilters((current) => !current)}>{moreFilters ? 'Menos filtros' : 'Mais filtros'}</button><button type="submit">Pesquisar</button></div>{moreFilters && <div className="document-filters-more"><label>Conteúdo do corpo<input value={filters.bodyQuery} onChange={(event) => updateFilter('bodyQuery', event.target.value)} placeholder="Texto presente no documento" /></label><label>Data inicial<input type="date" value={filters.dateFrom} onChange={(event) => updateFilter('dateFrom', event.target.value)} /></label><label>Data final<input type="date" min={filters.dateFrom || undefined} value={filters.dateTo} onChange={(event) => updateFilter('dateTo', event.target.value)} /></label><button type="button" className="secondary-action" onClick={clearFilters}>Limpar filtros</button></div>}</form><div className="document-results-summary"><strong>{result?.total ?? 0}</strong> registro(s) encontrado(s)</div><div className="data-table-wrap"><table className="data-table"><thead><tr><th>Número</th><th>Tipo</th><th>Assunto</th><th>Origem</th><th>Situação</th><th>Ação</th></tr></thead><tbody>{result?.items.length ? result.items.map((item) => <tr key={item.id} className={item.situation === 'UNREAD' || item.situation === 'OVERDUE' ? 'unread-row' : undefined}><td><strong>{item.documentNumber ? `${item.documentNumber}${item.originAcronym ? ` ${item.originAcronym}` : ''}` : 'Rascunho'}</strong><small>{new Date(item.sentAt ?? item.updatedAt).toLocaleString('pt-BR')}</small></td><td>{item.typeName}</td><td className="subject-cell">{item.subject}</td><td title={`${item.originSecretariatName} / ${item.originUnitName}`}>{item.originUnitName}</td><td><SituationChip situation={item.situation} /></td><td><button type="button" className="edit-button" onClick={() => void open(item.id)}>Visualizar</button></td></tr>) : <tr><td className="table-empty" colSpan={6}>Nenhum documento encontrado.</td></tr>}</tbody></table></div><footer className="table-footer"><span>Página {page} de {pageCount}</span><div className="pagination"><button type="button" disabled={page <= 1} onClick={() => setPage((value) => value - 1)}>Anterior</button><button type="button" disabled={page >= pageCount} onClick={() => setPage((value) => value + 1)}>Próximo</button></div></footer></section>
      {selected && <div className="modal-backdrop" role="presentation"><section className="edit-modal document-modal" role="dialog" aria-modal="true" aria-labelledby="document-title"><header className="modal-heading"><div><p className="eyebrow">{selected.typeName} · {selected.documentNumber ? `${selected.documentNumber}${selected.originAcronym ? ` ${selected.originAcronym}` : ''}` : `Rascunho · versão ${selected.versionNumber}`}</p><h3 id="document-title">{selected.subject}</h3></div><button type="button" aria-label="Fechar" onClick={closeDocument}>×</button></header>{editing ? <DocumentEditor documentId={selected.id} onCancel={() => setEditing(false)} onComplete={() => { setSelected(null); setReload((value) => value + 1); setMessage('Nova versão do rascunho salva.'); }} /> : <div className="document-detail">{selected.cancellation && <p className="document-cancelled-note" role="note"><strong>Documento cancelado em {new Date(selected.cancellation.cancelledAt).toLocaleString('pt-BR')}{selected.cancellation.cancelledByName ? ` por ${selected.cancellation.cancelledByName}` : ''}</strong><span>Motivo: {selected.cancellation.reason}</span></p>}{selected.replyTo && <p className="document-relation-note"><strong>Resposta ao documento {selected.replyTo.documentNumber ?? 'sem numeração'}</strong><span>{selected.replyTo.subject}</span></p>}<OfficialDocumentPreview detail={selected} branding={branding} />{selected.attachments.length > 0 && <section className="document-attachments"><div className="document-attachments-heading"><div><strong>Anexos</strong><small>Arquivos vinculados permanentemente a este documento.</small></div></div><div className="attachment-list">{selected.attachments.map((attachment) => <a key={attachment.id} href={`${apiBase}/v1/document-attachments/${attachment.id}`}><span><strong>{attachment.originalName}</strong><small>{formatBytes(attachment.sizeBytes)} · enviado por {attachment.uploadedByName}</small></span><b>Baixar</b></a>)}</div></section>}{(selected.status === 'SENT' || selected.status === 'CANCELLED') && <section className="document-tramitation"><div className="document-tramitation-summary"><strong>Ciências registradas</strong><small>{selected.acknowledgements.length ? `${selected.acknowledgements.length} usuário(s) confirmaram ciência.` : 'Nenhum usuário confirmou ciência até o momento.'}</small></div>{selected.acknowledgements.length > 0 && <ul>{selected.acknowledgements.map((item) => <li key={`${item.userId}-${item.acknowledgedAt}`}><span><strong>{item.userName}</strong><small>{item.unitName}</small></span><time>{new Date(item.acknowledgedAt).toLocaleString('pt-BR')}</time></li>)}</ul>}{selected.replies.length > 0 && <div className="document-replies"><strong>Respostas vinculadas</strong>{selected.replies.map((item) => <button type="button" key={item.id} onClick={() => void open(item.id)}><span>{item.documentNumber ? `Documento ${item.documentNumber}` : 'Rascunho de resposta'}</span><small>{item.subject}</small></button>)}</div>}</section>}{(selected.signatureRequests.length > 0 || (selected.status === 'DRAFT' && selected.viewer.isAuthor)) && <section className="signature-requests" aria-labelledby="signature-requests-title"><div className="signature-requests-heading"><strong id="signature-requests-title">Assinaturas de outros setores</strong><small>{selected.status === 'DRAFT' ? 'Disponibilize o rascunho para que outro setor o assine antes do envio.' : 'Setores convidados a assinar este documento.'}</small></div>{selected.signatureRequests.length > 0 ? <ul>{selected.signatureRequests.map((request) => <li key={request.id} className={request.status.toLowerCase()}><span><strong>{request.secretariatName} / {request.unitName}</strong><small>{request.status === 'SIGNED' && request.signerName ? `Assinado por ${request.signerName}${request.completedAt ? ` em ${new Date(request.completedAt).toLocaleString('pt-BR')}` : ''}` : request.status === 'CANCELLED' ? `Cancelada${request.completedAt ? ` em ${new Date(request.completedAt).toLocaleString('pt-BR')}` : ''}` : `Solicitada em ${new Date(request.requestedAt).toLocaleString('pt-BR')}`}</small></span><b>{requestStatusLabels[request.status]}</b>{request.status === 'PENDING' && selected.status === 'DRAFT' && selected.viewer.isAuthor && <button type="button" className="secondary-action" onClick={() => void cancelSignatureRequest(request.id)}>Cancelar</button>}</li>)}</ul> : <p className="signature-requests-empty">Nenhum setor convidado a assinar.</p>}{selected.status === 'DRAFT' && selected.viewer.isAuthor && <form className="signature-request-form" onSubmit={(event) => { event.preventDefault(); void requestSignature(); }}><label>Setores que devem assinar<SearchSelect clearOnSelect disabled={requestingSignature || requestableUnits.length === requestUnitIds.length || requestUnitIds.length >= 20} placeholder={requestableUnits.length === requestUnitIds.length ? 'Todos os setores disponíveis já foram escolhidos' : 'Digite para buscar e adicionar setores'} options={requestableUnits.filter((unit) => !requestUnitIds.includes(unit.id)).map((unit) => ({ value: unit.id, label: unit.name, hint: unit.secretariatName }))} onChange={(unitId) => setRequestUnitIds((current) => current.includes(unitId) ? current : [...current, unitId])} /></label><button type="submit" disabled={requestUnitIds.length === 0 || requestingSignature}>{requestingSignature ? 'Solicitando…' : requestUnitIds.length > 1 ? `Solicitar assinatura (${requestUnitIds.length})` : 'Solicitar assinatura'}</button></form>}{selected.status === 'DRAFT' && selected.viewer.isAuthor && requestUnitIds.length > 0 && <div className="recipient-chips signature-request-chips" aria-live="polite"><span>{requestUnitIds.length} setor(es) a convidar para assinar</span><ul>{requestUnitIds.map((id) => filterOptions.units.find((unit) => unit.id === id)).filter((unit): unit is NonNullable<typeof unit> => Boolean(unit)).map((unit) => <li key={unit.id} className="chip" title={`${unit.secretariatName} / ${unit.name}`}><span>{unit.name}</span><button type="button" className="chip-remove" aria-label={`Remover ${unit.name}`} title="Remover" onClick={() => setRequestUnitIds((current) => current.filter((item) => item !== unit.id))}><svg aria-hidden="true" viewBox="0 0 12 12"><path d="M3 3l6 6M9 3l-6 6" /></svg></button></li>)}</ul></div>}</section>}{selected.status === 'DRAFT' && !selected.viewer.isAuthor && <p className="document-security-note signature-invitation"><strong>{selected.viewer.pendingSignatureRequest ? 'Assinatura solicitada ao seu setor' : 'Assinatura do setor registrada'}</strong><span>{selected.viewer.pendingSignatureRequest ? `${selected.originSecretariatName} / ${selected.originUnitName} disponibilizou este rascunho para assinatura. O conteúdo não pode ser alterado por este setor.` : 'Este rascunho já foi assinado pelo seu setor e aguarda o envio pelo setor de origem.'}</span></p>}<div className="document-actions">{selected.status === 'DRAFT' ? <>{selected.viewer.isAuthor && !signed && <button type="button" className="secondary-action" onClick={() => setEditing(true)}>Editar rascunho</button>}{canSign && selected.viewer.canSign && <button type="button" onClick={() => { setSignaturePassword(''); setSignatureError(''); setConfirmation('sign'); }}>Assinar documento</button>}{selected.viewer.isAuthor && <button type="button" disabled={Boolean(sendBlockedReason)} title={sendBlockedReason} onClick={() => setConfirmation('send')}>Enviar e numerar</button>}</> : <>{selected.viewer.isRecipient && !readOnly && <button type="button" className={selected.acknowledgedByCurrentUser ? 'secondary-action' : undefined} disabled={selected.acknowledgedByCurrentUser} onClick={() => setConfirmation('acknowledge')}>{selected.acknowledgedByCurrentUser ? 'Ciência registrada' : 'Dar ciência'}</button>}{selected.viewer.isRecipient && canRespond && <button type="button" onClick={() => setConfirmation('reply')}>Responder</button>}{canCancel && selected.viewer.canCancel && !readOnly && <button type="button" className="danger-action" onClick={() => { setCancelError(''); setConfirmation('cancel'); }}>Cancelar documento</button>}<button type="button" className="document-pdf-button" onClick={printDocument}>Imprimir</button></>}<button type="button" className="secondary-action" onClick={closeDocument}>Fechar</button></div></div>}</section></div>}
      {confirmation === 'cancel' && selected ? <CancelDocumentDialog documentLabel={selected.documentNumber ? `O documento ${selected.typeName} ${selected.documentNumber}` : 'O documento'} error={cancelError} busy={confirming} onCancel={closeConfirmation} onConfirm={(reason, password) => void cancelDocument(reason, password)} /> : confirmation === 'sign' ? <SignaturePasswordDialog password={signaturePassword} error={signatureError} busy={confirming} onPasswordChange={(value) => { setSignaturePassword(value); setSignatureError(''); }} onCancel={closeConfirmation} onConfirm={() => void confirmSignature()} /> : confirmation && <ConfirmationDialog title={confirmation === 'send' ? 'Enviar e numerar documento' : confirmation === 'acknowledge' ? 'Registrar ciência' : 'Criar resposta'} message={confirmation === 'send' ? 'Após o envio e a numeração oficial, o documento não poderá mais ser editado.' : confirmation === 'acknowledge' ? 'A ciência é permanente e ficará visível ao setor remetente.' : 'Será criado um rascunho de resposta direcionado ao setor remetente.'} confirmLabel={confirmation === 'send' ? 'Enviar documento' : confirmation === 'acknowledge' ? 'Confirmar ciência' : 'Criar rascunho'} tone={confirmation === 'send' ? 'warning' : 'primary'} busy={confirming} onCancel={closeConfirmation} onConfirm={() => void confirmAction()} />}
  </section>;
}

export function SignatureValidator({ code }: { code: string }) {
  const [result, setResult] = useState<{ valid: boolean; validationCode: string; documentNumber: string | null; typeName: string; originName: string; signerName: string; signerJobTitle: string; signedAt: string; contentHash: string; documentCancelledAt: string | null } | null | undefined>(undefined); const [error, setError] = useState('');
  useEffect(() => { void api<NonNullable<typeof result>>(`/v1/document-validation/${encodeURIComponent(code)}`).then(setResult).catch((reason: unknown) => setError(errorText(reason, 'Não foi possível validar a assinatura.'))); }, [code]);
  return <main className="validation-page"><section className="validation-card"><p className="eyebrow">Validador público</p><h1>Autenticidade de documento</h1>{result === undefined && !error ? <p>Verificando assinatura…</p> : error ? <p className="form-error">{error}</p> : result && <><div className={`validation-status ${result.valid ? 'valid' : 'invalid'}`}><strong>{result.valid ? 'Assinatura válida' : 'Assinatura inválida'}</strong><span>{result.valid ? 'A versão registrada permanece íntegra e a assinatura foi confirmada.' : 'A integridade ou a validade desta assinatura não pôde ser confirmada.'}</span></div>{result.documentCancelledAt && <div className="validation-status invalid" role="alert"><strong>Documento cancelado</strong><span>Este documento foi cancelado pelo setor de origem em {new Date(result.documentCancelledAt).toLocaleString('pt-BR')} e não produz mais efeitos.</span></div>}<dl><div><dt>Documento</dt><dd>{result.typeName} {result.documentNumber ?? 'Rascunho assinado, ainda não enviado'}</dd></div><div><dt>Origem</dt><dd>{result.originName}</dd></div><div><dt>Assinante</dt><dd>{result.signerName} - {result.signerJobTitle}</dd></div><div><dt>Data</dt><dd>{new Date(result.signedAt).toLocaleString('pt-BR')}</dd></div><div><dt>Código</dt><dd>{result.validationCode}</dd></div><div><dt>Hash SHA-256</dt><dd className="validation-hash">{result.contentHash}</dd></div></dl></>}<a href="/">Ir para o sistema</a></section></main>;
}
