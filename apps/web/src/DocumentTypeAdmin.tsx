import { type FormEvent, useCallback, useEffect, useMemo, useState } from 'react';
import { api, errorText, invalidate } from './api';
type Scope = 'GLOBAL' | 'SECRETARIAT' | 'UNIT';
type DocumentType = { id: string; name: string; code: string; description?: string; numberingScope: Scope; annualReset: boolean; templateBody?: string; active: boolean };
const scopeLabels: Record<Scope, string> = { GLOBAL: 'Sequência global', SECRETARIAT: 'Por secretaria', UNIT: 'Por setor' };

function payload(form: FormData) {
  return { name: form.get('name'), code: form.get('code'), description: form.get('description') || undefined, numberingScope: form.get('numberingScope'), annualReset: form.get('annualReset') === 'true', templateBody: form.get('templateBody') || undefined, active: form.get('active') === 'true' };
}

export function DocumentTypeAdmin() {
  const [items, setItems] = useState<DocumentType[]>([]);
  const [search, setSearch] = useState('');
  const [message, setMessage] = useState('');
  const [editing, setEditing] = useState<DocumentType | null>(null);
  const [creating, setCreating] = useState(false);
  const [modalError, setModalError] = useState('');
  const [saving, setSaving] = useState(false);
  const load = useCallback(async () => {
    try { setItems(await api<DocumentType[]>('/v1/document-types')); }
    catch (error) { throw new Error(errorText(error, 'Não foi possível carregar os tipos documentais.')); }
  }, []);
  useEffect(() => { void load().catch((error: Error) => setMessage(error.message)); }, [load]);
  const filtered = useMemo(() => {
    const query = search.trim().toLocaleLowerCase('pt-BR');
    if (!query) return items;
    return items.filter((item) => [item.name, item.code, item.description, scopeLabels[item.numberingScope], item.active ? 'ativo' : 'inativo'].some((value) => value?.toLocaleLowerCase('pt-BR').includes(query)));
  }, [items, search]);

  async function save(event: FormEvent<HTMLFormElement>, current?: DocumentType) {
    event.preventDefault();
    const form = event.currentTarget;
    setModalError(''); setMessage(''); setSaving(true);
    // Erros ficam no próprio modal, para não se perderem atrás do fundo desfocado.
    try { await api(`/v1/document-types${current ? `/${current.id}` : ''}`, { method: current ? 'PUT' : 'POST', body: payload(new FormData(form)) }); }
    catch (error) { setModalError(errorText(error, 'Não foi possível salvar o tipo documental.')); return; }
    finally { setSaving(false); }
    // Os tipos ativos aparecem nas opções do editor de documentos, que ficam em cache.
    invalidate('/v1/documents/options');
    setEditing(null);
    setCreating(false);
    setMessage(`Tipo documental ${current ? 'atualizado' : 'cadastrado'} e registrado na auditoria.`);
    await load();
  }

  return <div className="configuration-module"><div className="configuration-workspace records-only">
    <div className="records-panel tabular-records"><div className="records-heading user-records-heading"><div><h3>Tipos documentais cadastrados</h3><small>{filtered.length} resultado(s)</small></div><button type="button" className="page-action" onClick={() => { setModalError(''); setCreating(true); }}>Cadastrar novo tipo documental</button></div><div className="table-toolbar"><span>{filtered.length} registro(s)</span><label className="module-search"><span>Pesquisar</span><input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Nome, código, escopo ou situação" /></label></div>
      <div className="data-table-wrap"><table className="data-table"><thead><tr><th>Ações</th><th>Código</th><th>Tipo documental</th><th>Numeração</th><th>Situação</th></tr></thead><tbody>{filtered.length === 0 ? <tr><td colSpan={5} className="table-empty">Nenhum tipo documental encontrado.</td></tr> : filtered.map((item) => <tr key={item.id}><td><button type="button" className="edit-button" onClick={() => { setModalError(''); setEditing(item); }}>Editar</button></td><td><strong>{item.code}</strong></td><td><strong>{item.name}</strong><small>{item.description || 'Sem descrição'}</small></td><td>{scopeLabels[item.numberingScope]}<small>1{item.annualReset ? '/ANO' : ''}</small></td><td><span className={`status-badge ${item.active ? 'active' : 'inactive'}`}>{item.active ? 'Ativo' : 'Inativo'}</span></td></tr>)}</tbody></table></div>
    </div>
  </div>{message && <p className="admin-message" role="status">{message}</p>}
  {editing && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setEditing(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="edit-document-type-title"><div className="modal-heading"><div><p className="eyebrow">Configuração documental</p><h3 id="edit-document-type-title">Editar tipo documental</h3></div><button type="button" aria-label="Fechar edição" onClick={() => setEditing(null)}>×</button></div><form onSubmit={(event) => void save(event, editing)}>
    <div className="modal-fields"><label>Nome<input name="name" required minLength={2} maxLength={160} defaultValue={editing.name} /></label><label>Código<input name="code" required maxLength={20} pattern="[A-Za-z0-9_-]+" defaultValue={editing.code} /></label></div>
    <label>Escopo<select name="numberingScope" defaultValue={editing.numberingScope}><option value="UNIT">Por setor</option><option value="SECRETARIAT">Por secretaria</option><option value="GLOBAL">Sequência global</option></select></label>
    <label>Descrição<input name="description" maxLength={500} defaultValue={editing.description ?? ''} /></label><div className="modal-fields"><label>Reinício anual<select name="annualReset" defaultValue={String(editing.annualReset)}><option value="true">Sim</option><option value="false">Não</option></select></label><label>Situação<select name="active" defaultValue={String(editing.active)}><option value="true">Ativo</option><option value="false">Inativo</option></select></label></div>
    <label>Modelo de conteúdo<textarea name="templateBody" maxLength={20000} rows={7} defaultValue={editing.templateBody ?? ''} /></label>{modalError && <p className="profile-help permission-warning" role="alert">{modalError}</p>}<div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setEditing(null)}>Cancelar</button><button type="submit">Salvar alterações</button></div>
  </form></section></div>}
  {creating && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setCreating(false); }} onKeyDown={(event) => { if (event.key === 'Escape') setCreating(false); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="create-document-type-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro</p><h3 id="create-document-type-title">Novo tipo documental</h3></div><button type="button" aria-label="Fechar cadastro" onClick={() => setCreating(false)}>×</button></div><form onSubmit={(event) => void save(event)}>
      <div className="modal-fields"><label>Nome<input name="name" required minLength={2} maxLength={160} /></label><label>Código<input name="code" required minLength={2} maxLength={20} pattern="[A-Za-z0-9_-]+" placeholder="CI" /></label></div>
      <label>Escopo da sequência<select name="numberingScope" defaultValue="UNIT"><option value="UNIT">Por setor</option><option value="SECRETARIAT">Por secretaria</option><option value="GLOBAL">Sequência global</option></select></label>
      <label>Descrição<input name="description" maxLength={500} /></label>
      <div className="modal-fields"><label>Reinício anual<select name="annualReset" defaultValue="true"><option value="true">Sim</option><option value="false">Não</option></select></label><label>Situação<select name="active" defaultValue="true"><option value="true">Ativo</option><option value="false">Inativo</option></select></label></div>
      <label>Modelo de conteúdo (opcional)<textarea name="templateBody" maxLength={20000} rows={6} placeholder="Texto-base que será carregado na criação do documento." /></label>
      <p className="profile-help">A numeração será reservada de forma transacional para impedir duplicidades. Formato: número/ano.</p>
      {modalError && <p className="profile-help permission-warning" role="alert">{modalError}</p>}
      <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setCreating(false)}>Cancelar</button><button type="submit" disabled={saving}>{saving ? 'Cadastrando…' : 'Cadastrar tipo documental'}</button></div>
  </form></section></div>}</div>;
}
