import { type FormEvent, useCallback, useEffect, useState } from 'react';
import { ApiError, api, errorText } from './api';
import { defaultConsentTermContent, defaultConsentTermTitle } from './consentTermTemplate';

export type ConsentTermVersion = { id: string; version: number; title: string; content: string; contentHash: string; publishedAt: string; publishedByName: string; current: boolean };

const dateTime = (value: string) => new Date(value).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' });

/** Configurações › Termo de consentimento: versões publicadas (imutáveis) e nova versão. Os aceites ficam na Auditoria. */
export function ConsentTermsAdmin() {
  const [items, setItems] = useState<ConsentTermVersion[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [message, setMessage] = useState('');
  const [publishing, setPublishing] = useState(false);
  const [useTemplate, setUseTemplate] = useState(false);
  const [modalError, setModalError] = useState('');
  const [saving, setSaving] = useState(false);
  const current = items.find((item) => item.current);

  const load = useCallback(async () => {
    try { setItems((await api<{ items: ConsentTermVersion[] }>('/v1/consent-terms')).items); setLoaded(true); }
    catch (error) { setMessage(errorText(error, 'Não foi possível carregar o termo de consentimento.')); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  async function publish(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setModalError(''); setMessage(''); setSaving(true);
    let created: ConsentTermVersion;
    try { created = await api<ConsentTermVersion>('/v1/consent-terms', { method: 'POST', body: { title: form.get('title'), content: form.get('content') } }); }
    catch (error) { setModalError(errorText(error, 'Não foi possível publicar a nova versão.')); return; }
    finally { setSaving(false); }
    setPublishing(false);
    setMessage(`Versão ${created.version} publicada e registrada na auditoria. Todos os usuários deverão aceitá-la no próximo acesso.`);
    await load();
  }

  return <div className="configuration-module"><div className="configuration-workspace records-only">
    <div className="records-panel consent-current">
      <div className="records-heading user-records-heading"><div><h3>Versão vigente</h3><small>{current ? `Versão ${current.version} · publicada em ${dateTime(current.publishedAt)} por ${current.publishedByName}` : 'Nenhum termo publicado: o sistema não exige aceite.'}</small></div><button type="button" className="page-action" disabled={!loaded} onClick={() => { setModalError(''); setUseTemplate(false); setPublishing(true); }}>{current ? 'Publicar nova versão' : 'Publicar termo'}</button></div>
      <div className="consent-current-body">{current ? <>
        <p className="profile-help">Cada aceite é registrado na Auditoria (ação "Termo de consentimento aceito"), com usuário, setor, data e hora, versão, hash do texto e navegador.</p>
        <article className="consent-text" aria-label={`Texto da versão ${current.version}`}><h4>{current.title}</h4><p>{current.content}</p></article>
        <p className="profile-help">Hash SHA-256 do texto: <code>{current.contentHash}</code></p>
      </> : <p className="profile-help">Publique a primeira versão para que todos os usuários precisem aceitá-la antes de usar o sistema.</p>}</div>
    </div>
    <div className="records-panel tabular-records">
      <div className="records-heading user-records-heading"><div><h3>Histórico de versões</h3><small>{items.length} versão(ões). Versões publicadas não podem ser alteradas nem excluídas.</small></div></div>
      <div className="data-table-wrap"><table className="data-table"><thead><tr><th>Versão</th><th>Título</th><th>Publicação</th><th>Situação</th></tr></thead><tbody>
        {items.length === 0 ? <tr><td colSpan={4} className="table-empty">{loaded ? 'Nenhuma versão publicada.' : 'Carregando…'}</td></tr> : items.map((item) => <tr key={item.id}>
          <td><strong>v{item.version}</strong></td>
          <td><strong>{item.title}</strong></td>
          <td>{dateTime(item.publishedAt)}<small>{item.publishedByName}</small></td>
          <td><span className={`status-badge ${item.current ? 'active' : 'inactive'}`}>{item.current ? 'Vigente' : 'Substituída'}</span></td>
        </tr>)}
      </tbody></table></div>
    </div>
  </div>{message && <p className="admin-message" role="status">{message}</p>}

  {publishing && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setPublishing(false); }} onKeyDown={(event) => { if (event.key === 'Escape') setPublishing(false); }}><section className="edit-modal consent-modal" role="dialog" aria-modal="true" aria-labelledby="publish-consent-title"><div className="modal-heading"><div><p className="eyebrow">Termo de consentimento</p><h3 id="publish-consent-title">{current ? `Nova versão (v${current.version + 1})` : 'Primeira versão (v1)'}</h3></div><button type="button" aria-label="Fechar publicação" onClick={() => setPublishing(false)}>×</button></div><form key={useTemplate ? 'modelo' : 'vigente'} onSubmit={(event) => void publish(event)}>
    <label>Título<input name="title" required minLength={3} maxLength={160} defaultValue={!useTemplate && current ? current.title : defaultConsentTermTitle} /></label>
    <label>Texto do termo<textarea name="content" required minLength={20} maxLength={50000} rows={14} defaultValue={!useTemplate && current ? current.content : defaultConsentTermContent} /></label>
    <div className="consent-template-row"><p className="profile-help">{current && !useTemplate ? 'O texto da versão vigente foi carregado para edição.' : 'Texto-padrão carregado. Ajuste-o conforme a orientação da Procuradoria antes de publicar.'}</p>{current && !useTemplate && <button type="button" className="secondary-button" onClick={() => setUseTemplate(true)}>Usar texto padrão</button>}</div>
    <p className="profile-help permission-warning">Ao publicar, esta versão passa a valer imediatamente e <strong>todos os usuários precisarão aceitá-la novamente</strong> para continuar usando o sistema. A versão publicada não pode ser editada nem excluída.</p>
    {modalError && <p className="profile-help permission-warning" role="alert">{modalError}</p>}
    <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setPublishing(false)}>Cancelar</button><button type="submit" disabled={saving}>{saving ? 'Publicando…' : 'Publicar versão'}</button></div>
  </form></section></div>}

  </div>;
}

/** Tela exibida após o login enquanto houver versão vigente do termo não aceita. */
export function ConsentAcceptance({ term, userName, onAccepted, onOutdated, onLogout }: { term: { id: string; version: number; title: string; content: string; publishedAt: string }; userName: string; onAccepted: () => void; onOutdated: () => void; onLogout: () => void }) {
  const [agreed, setAgreed] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  async function accept(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!agreed) return;
    setSubmitting(true); setError('');
    try { await api(`/v1/consent-terms/${term.id}/acceptance`, { method: 'POST' }); onAccepted(); }
    catch (reason) {
      setError(errorText(reason, 'Não foi possível registrar o aceite.'));
      // Uma nova versão publicada enquanto a tela estava aberta: recarrega a versão vigente.
      if (reason instanceof ApiError && reason.status === 409) onOutdated();
    } finally { setSubmitting(false); }
  }
  return <div className="auth-form consent-acceptance" aria-labelledby="consent-title">
    <p className="eyebrow">Termo de consentimento · versão {term.version}</p>
    <h1 id="consent-title">{term.title}</h1>
    <p className="auth-help">Olá, {userName}. Para usar o sistema, leia e aceite o termo abaixo. Seu aceite fica registrado com data e hora.</p>
    <article className="consent-text" tabIndex={0} aria-label="Texto do termo"><p>{term.content}</p></article>
    <p className="consent-published">Publicado em {dateTime(term.publishedAt)}.</p>
    <form onSubmit={(event) => void accept(event)}>
      <label className="consent-check"><input type="checkbox" checked={agreed} onChange={(event) => setAgreed(event.target.checked)} /><span>Li e concordo com o termo de consentimento (versão {term.version}).</span></label>
      {error && <p className="form-error" role="alert">{error}</p>}
      <button className="auth-submit" type="submit" disabled={!agreed || submitting}>{submitting ? 'Registrando…' : 'Concordar e continuar'}</button>
      <button className="secondary-button" type="button" onClick={onLogout}>Sair</button>
    </form>
  </div>;
}
