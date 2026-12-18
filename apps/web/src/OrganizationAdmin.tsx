import { type FormEvent, useCallback, useEffect, useState } from 'react';
import { formatCnpj, formatCpf, formatPhone, formatPostalCode } from './input-masks';
import { DocumentTypeAdmin } from './DocumentTypeAdmin';
import { ConfirmationDialog } from './ConfirmationDialog';
import { PageHeader } from './ui';

type UnitSituation = 'active' | 'readOnly' | 'inactive';
const unitSituationLabels: Record<UnitSituation, string> = { active: 'Ativo', readOnly: 'Apenas leitura', inactive: 'Inativo' };
function unitSituation(unit: { active: boolean; readOnly?: boolean }): UnitSituation { return !unit.active ? 'inactive' : unit.readOnly ? 'readOnly' : 'active'; }

interface Snapshot {
  secretariats: Secretariat[];
  units: Array<{ id: string; secretariatId: string; name: string; acronym: string | null; active: boolean; readOnly?: boolean }>;
  users: Array<{ id: string; name: string; login: string | null; email: string | null; registration: string | null; jobTitle: string | null; active: boolean; type: 'USER' | 'ADMIN'; status: string }>;
  memberships: Array<{ userId: string; unitId: string; isDefault: boolean; active: boolean }>;
  permissions: Array<{ id: string; code: string; category: string; name: string; description: string; basic: boolean; administrative: boolean }>;
  permissionGrants: Array<{ userId: string; unitId: string; permissionCode: string }>;
  institution: { legalName: string; taxId: string; street: string; number: string; complement?: string; district: string; city: string; state: string; stateName: string | null; postalCode: string; phone: string; emails: string[]; site?: string; crestFileName: string | null; crestMimeType: string | null } | null;
  retentionPolicy: { status: 'DRAFT' | 'ACTIVE'; documentRetentionYears?: number; auditRetentionYears?: number; authenticationRetentionDays?: number; sessionRetentionDays?: number; backupRetentionDays?: number; legalBasis?: string; effectiveFrom?: string; automaticDeletionEnabled: false } | null;
}

import { api, apiBase, errorText, invalidate, notifyChange, requestSessionRefresh } from './api';
import { SearchSelect } from './SearchSelect';
import { ConsentTermsAdmin } from './ConsentTermsAdmin';

// Alterações na estrutura podem mudar os setores oferecidos no editor de documentos.
type Secretariat = { id: string; name: string; street?: string | null; number?: string | null; complement?: string | null; district?: string | null; postalCode?: string | null; phone?: string | null; active: boolean };

/** Campos opcionais de endereço e telefone; vazios são omitidos e o rodapé usa os dados da prefeitura. */
function secretariatContact(form: FormData): Record<string, string> {
  const body: Record<string, string> = {};
  for (const field of ['street', 'number', 'complement', 'district', 'postalCode', 'phone'] as const) {
    const value = String(form.get(field) ?? '').trim();
    if (value) body[field] = value;
  }
  return body;
}

function secretariatAddress(item: Secretariat): string | null {
  if (!item.street) return null;
  return [`${item.street}${item.number ? `, ${item.number}` : ''}${item.complement ? `, ${item.complement}` : ''}`, item.district].filter(Boolean).join(' - ');
}

function SecretariatContactFields({ secretariat }: { secretariat?: Secretariat }) {
  return <fieldset className="secretariat-contact">
    <legend>Endereço e telefone do rodapé dos documentos</legend>
    <p className="profile-help">Opcional. Sem endereço, o rodapé dos documentos usa o endereço da prefeitura; sem telefone, o telefone da prefeitura. Informado o logradouro, número e bairro são obrigatórios.</p>
    <label className="span-2">Logradouro<input name="street" minLength={2} maxLength={160} defaultValue={secretariat?.street ?? ''} /></label>
    <label>Número<input name="number" maxLength={20} defaultValue={secretariat?.number ?? ''} /></label>
    <label>Complemento<input name="complement" maxLength={120} defaultValue={secretariat?.complement ?? ''} /></label>
    <label>Bairro<input name="district" minLength={2} maxLength={160} defaultValue={secretariat?.district ?? ''} /></label>
    <label>CEP<input name="postalCode" inputMode="numeric" maxLength={9} placeholder="00000-000" defaultValue={formatPostalCode(secretariat?.postalCode ?? '')} onChange={(event) => { event.currentTarget.value = formatPostalCode(event.currentTarget.value); }} /></label>
    <label>Telefone<input name="phone" inputMode="tel" maxLength={15} placeholder="(00) 00000-0000" defaultValue={formatPhone(secretariat?.phone ?? '')} onChange={(event) => { event.currentTarget.value = formatPhone(event.currentTarget.value); }} /></label>
  </fieldset>;
}

function organizationChanged() { invalidate('/v1/documents/options'); notifyChange('organization'); }

const brazilianStates: ReadonlyArray<readonly [string, string]> = [
  ['AC', 'Acre'], ['AL', 'Alagoas'], ['AP', 'Amapá'], ['AM', 'Amazonas'], ['BA', 'Bahia'], ['CE', 'Ceará'], ['DF', 'Distrito Federal'],
  ['ES', 'Espírito Santo'], ['GO', 'Goiás'], ['MA', 'Maranhão'], ['MT', 'Mato Grosso'], ['MS', 'Mato Grosso do Sul'], ['MG', 'Minas Gerais'],
  ['PA', 'Pará'], ['PB', 'Paraíba'], ['PR', 'Paraná'], ['PE', 'Pernambuco'], ['PI', 'Piauí'], ['RJ', 'Rio de Janeiro'], ['RN', 'Rio Grande do Norte'],
  ['RS', 'Rio Grande do Sul'], ['RO', 'Rondônia'], ['RR', 'Roraima'], ['SC', 'Santa Catarina'], ['SP', 'São Paulo'], ['SE', 'Sergipe'], ['TO', 'Tocantins'],
];

export type ConfigurationModule = 'general' | 'secretariats' | 'units' | 'users' | 'documentTypes' | 'consentTerms';

function matchesSearch(query: string, values: Array<string | null | undefined>): boolean {
  const normalizedQuery = query.trim().normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  if (!normalizedQuery) return true;
  return values.some((value) => value?.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().includes(normalizedQuery));
}

function SearchField({ value, onChange, label }: { value: string; onChange: (value: string) => void; label: string }) {
  return <label className="module-search"><span>Pesquisar</span><input type="search" value={value} onChange={(event) => onChange(event.target.value)} placeholder={label} /></label>;
}

function TableToolbar({ pageSize, onPageSizeChange, search, onSearchChange, searchLabel }: { pageSize: number; onPageSizeChange: (value: number) => void; search: string; onSearchChange: (value: string) => void; searchLabel: string }) {
  return <div className="table-toolbar"><label className="page-size-field">Resultados por página<select value={pageSize} onChange={(event) => onPageSizeChange(Number(event.target.value))}><option value={10}>10</option><option value={25}>25</option><option value={50}>50</option></select></label><SearchField value={search} onChange={onSearchChange} label={searchLabel} /></div>;
}

function TableFooter({ first, last, total, page, pageCount, onPageChange }: { first: number; last: number; total: number; page: number; pageCount: number; onPageChange: (value: number) => void }) {
  return <div className="table-footer"><span>Mostrando {first} a {last} de {total} registro(s)</span><div className="pagination"><button type="button" disabled={page === 1} onClick={() => onPageChange(page - 1)}>Anterior</button><span>Página {page} de {pageCount}</span><button type="button" disabled={page === pageCount} onClick={() => onPageChange(page + 1)}>Próximo</button></div></div>;
}

function paginate<T>(items: T[], requestedPage: number, pageSize: number) {
  const pageCount = Math.max(1, Math.ceil(items.length / pageSize));
  const page = Math.min(requestedPage, pageCount);
  return {
    page,
    pageCount,
    items: items.slice((page - 1) * pageSize, page * pageSize),
    first: items.length === 0 ? 0 : (page - 1) * pageSize + 1,
    last: Math.min(page * pageSize, items.length),
  };
}

function loginFromName(name: string): string {
  const parts = name.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().match(/[a-z0-9]+/g) ?? [];
  if (parts.length === 0) return '';
  return `${parts[0]}.${parts.at(-1)}`;
}

export function OrganizationAdmin({ canManageUsers, canManageMemberships, canManagePermissions, currentUnitId, currentUserId, activeModule }: { canManageUsers: boolean; canManageMemberships: boolean; canManagePermissions: boolean; currentUnitId: string | null; currentUserId: string; activeModule: ConfigurationModule }) {
  const [data, setData] = useState<Snapshot | null>(null);
  const [message, setMessage] = useState('');
  const [permissionsUser, setPermissionsUser] = useState<Snapshot['users'][number] | null>(null);
  const [permissionSearch, setPermissionSearch] = useState('');
  const [permissionsUnitId, setPermissionsUnitId] = useState('');
  const [searches, setSearches] = useState<Record<ConfigurationModule, string>>({ general: '', secretariats: '', units: '', users: '', documentTypes: '', consentTerms: '' });
  const [newUserName, setNewUserName] = useState('');
  const [newUserLogin, setNewUserLogin] = useState('');
  const [creatingUser, setCreatingUser] = useState(false);
  const [creatingRecord, setCreatingRecord] = useState<'secretariats' | 'units' | null>(null);
  const [createRecordError, setCreateRecordError] = useState('');
  const [createRecordSaving, setCreateRecordSaving] = useState(false);
  const [createUserError, setCreateUserError] = useState('');
  const [createUserSaving, setCreateUserSaving] = useState(false);
  const [crestVersion, setCrestVersion] = useState(0);
  const [editingUser, setEditingUser] = useState<Snapshot['users'][number] | null>(null);
  const [editingSecretariat, setEditingSecretariat] = useState<Snapshot['secretariats'][number] | null>(null);
  const [editingUnit, setEditingUnit] = useState<Snapshot['units'][number] | null>(null);
  const [membershipsUser, setMembershipsUser] = useState<Snapshot['users'][number] | null>(null);
  const [membershipError, setMembershipError] = useState('');
  const [membershipSaving, setMembershipSaving] = useState(false);
  const [accessResetConfirmation, setAccessResetConfirmation] = useState<{ user: Snapshot['users'][number]; kind: 'password' | 'mfa' } | null>(null);
  const [resettingAccess, setResettingAccess] = useState(false);
  const [userPage, setUserPage] = useState(1);
  const [userPageSize, setUserPageSize] = useState(10);
  const [listPages, setListPages] = useState({ secretariats: 1, units: 1 });
  const [listPageSizes, setListPageSizes] = useState({ secretariats: 10, units: 10 });

  function setModuleSearch(module: ConfigurationModule, value: string) {
    setSearches((current) => ({ ...current, [module]: value }));
    if (module === 'users') setUserPage(1);
    if (module === 'secretariats' || module === 'units') setListPages((current) => ({ ...current, [module]: 1 }));
  }

  function setListPageSize(module: 'secretariats' | 'units', value: number) {
    setListPageSizes((current) => ({ ...current, [module]: value }));
    setListPages((current) => ({ ...current, [module]: 1 }));
  }

  const load = useCallback(async () => {
    try { setData(await api<Snapshot>('/v1/organization')); }
    catch (error) { throw new Error(errorText(error, 'Não foi possível carregar os cadastros.')); }
  }, []);

  useEffect(() => { void load().catch((error: Error) => setMessage(error.message)); }, [load]);

  /** Cadastro de secretaria ou setor feito no modal: o erro fica no próprio modal e o sucesso o fecha. */
  async function createRecord(event: FormEvent<HTMLFormElement>, path: 'secretariats' | 'units', transform: (form: FormData) => object, success: string, failure: string) {
    event.preventDefault();
    const body = transform(new FormData(event.currentTarget));
    setCreateRecordError(''); setMessage(''); setCreateRecordSaving(true);
    try { await api(`/v1/organization/${path}`, { method: 'POST', body }); }
    catch (error) { setCreateRecordError(errorText(error, failure)); return; }
    finally { setCreateRecordSaving(false); }
    organizationChanged(); setCreatingRecord(null); setMessage(success);
    await load();
  }

  async function createUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setCreateUserError(''); setMessage(''); setCreateUserSaving(true);
    try { await api('/v1/organization/users', { method: 'POST', body: { name: form.get('name'), login: form.get('login'), email: form.get('email') || undefined, cpf: form.get('cpf'), registration: form.get('registration') || undefined, jobTitle: form.get('jobTitle'), active: form.get('active') === 'true', type: form.get('type') } }); }
    catch (error) { setCreateUserError(errorText(error, 'Não foi possível cadastrar o usuário.')); return; }
    finally { setCreateUserSaving(false); }
    organizationChanged(); setCreatingUser(false); setNewUserName(''); setNewUserLogin('');
    setMessage('Usuário cadastrado e registrado na auditoria. No primeiro acesso, será obrigatório definir uma senha pessoal.');
    await load();
  }

  async function updateUser(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editingUser) return;
    const form = new FormData(event.currentTarget);
    try {
      await api(`/v1/organization/users/${editingUser.id}`, { method: 'PUT', body: {
        name: form.get('name'), login: form.get('login'), jobTitle: form.get('jobTitle'),
        email: form.get('email') || undefined, registration: form.get('registration') || undefined,
        active: form.get('active') === 'true', type: form.get('type'),
      } });
    } catch (error) { setMessage(errorText(error, 'Não foi possível editar o usuário.')); return; }
    setEditingUser(null);
    setMessage('Usuário atualizado e alteração registrada na auditoria.');
    await load();
  }

  async function confirmUserAccessReset() {
    if (!accessResetConfirmation) return;
    const { user, kind } = accessResetConfirmation;
    setResettingAccess(true);
    try { await api(`/v1/organization/users/${user.id}/reset-${kind}`, { method: 'POST' }); }
    catch (error) {
      setMessage(errorText(error, 'Não foi possível concluir a redefinição.'));
      setResettingAccess(false);
      setAccessResetConfirmation(null);
      return;
    }
    setMessage(kind === 'password' ? 'Senha redefinida para Mudar@123!. O usuário deverá alterá-la no próximo acesso e as sessões anteriores foram revogadas.' : 'MFA redefinido. O administrador deverá cadastrar novamente o aplicativo autenticador e as sessões anteriores foram revogadas.');
    if (editingUser?.id === user.id) setEditingUser(null);
    setResettingAccess(false);
    setAccessResetConfirmation(null);
    await load();
  }

  async function updateSecretariat(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editingSecretariat) return;
    const form = new FormData(event.currentTarget);
    try { await api(`/v1/organization/secretariats/${editingSecretariat.id}`, { method: 'PUT', body: { name: form.get('name'), ...secretariatContact(form), active: form.get('active') === 'true' } }); }
    catch (error) { setMessage(errorText(error, 'Não foi possível editar a secretaria.')); return; }
    organizationChanged(); setEditingSecretariat(null); setMessage('Secretaria atualizada e alteração registrada na auditoria.'); await load();
  }

  async function updateUnit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editingUnit) return;
    const form = new FormData(event.currentTarget);
    try { await api(`/v1/organization/units/${editingUnit.id}`, { method: 'PUT', body: { secretariatId: form.get('secretariatId'), name: form.get('name'), acronym: form.get('acronym') || undefined, active: form.get('situation') !== 'inactive', readOnly: form.get('situation') === 'readOnly' } }); }
    catch (error) { setMessage(errorText(error, 'Não foi possível editar o setor.')); return; }
    organizationChanged(); setEditingUnit(null); setMessage('Setor atualizado e alteração registrada na auditoria.'); await load();
  }

  /** Cria, reativa, inativa ou marca como padrão um vínculo do usuário aberto no modal de vínculos. */
  async function saveMembership(request: { method: 'POST' | 'PUT'; body: { userId: string; unitId: string; isDefault: boolean; active?: boolean } }, success: string): Promise<boolean> {
    setMembershipError(''); setMessage(''); setMembershipSaving(true);
    try { await api('/v1/organization/memberships', { method: request.method, body: request.body }); }
    catch (error) { setMembershipError(errorText(error, 'Não foi possível salvar o vínculo.')); return false; }
    finally { setMembershipSaving(false); }
    organizationChanged(); setMessage(success); await load();
    return true;
  }

  async function changePermission(permissionCode: string, granted: boolean) {
    if (!permissionsUser || !permissionsUnitId) return;
    try { await api('/v1/organization/user-permissions', { method: 'PUT', body: { userId: permissionsUser.id, unitId: permissionsUnitId, permissionCode, granted } }); }
    catch (error) { setMessage(errorText(error, 'Não foi possível alterar a permissão.')); return; }
    setMessage(granted ? 'Permissão concedida e auditada.' : 'Permissão retirada e auditada.');
    // Alterar as próprias permissões no setor ativo muda o menu e o acesso da sessão em uso.
    if (permissionsUser.id === currentUserId && permissionsUnitId === currentUnitId) requestSessionRefresh();
    await load();
  }

  async function saveInstitution(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      await api('/v1/organization/institution', { method: 'PUT', body: {
        legalName: form.get('legalName'), taxId: form.get('taxId'), street: form.get('street'), number: form.get('number'),
        complement: form.get('complement') || undefined, district: form.get('district'), city: form.get('city'), state: form.get('state'),
        postalCode: form.get('postalCode'), phone: form.get('phone'),
        emails: String(form.get('emails') ?? '').split(',').map((email) => email.trim()).filter(Boolean), site: form.get('site') || undefined,
      } });
    } catch (error) { setMessage(errorText(error, 'Não foi possível salvar as configurações gerais.')); return; }
    setMessage('Configurações gerais salvas e auditadas.');
    await load();
    notifyChange('branding');
  }

  async function saveRetentionPolicy(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const optionalNumber = (name: string) => form.get(name) ? Number(form.get(name)) : undefined;
    const effectiveFrom = String(form.get('effectiveFrom') ?? '');
    try { await api('/v1/organization/retention-policy', { method: 'PUT', body: { status: form.get('status'), documentRetentionYears: optionalNumber('documentRetentionYears'), auditRetentionYears: optionalNumber('auditRetentionYears'), authenticationRetentionDays: optionalNumber('authenticationRetentionDays'), sessionRetentionDays: optionalNumber('sessionRetentionDays'), backupRetentionDays: optionalNumber('backupRetentionDays'), legalBasis: form.get('legalBasis') || undefined, effectiveFrom: effectiveFrom ? new Date(`${effectiveFrom}T00:00:00-03:00`).toISOString() : undefined } }); }
    catch (error) { setMessage(errorText(error, 'Não foi possível salvar a política de retenção.')); return; }
    setMessage('Política de retenção salva e registrada na auditoria. Nenhuma exclusão automática foi habilitada.');
    await load();
  }

  async function uploadCrest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const file = form.get('crest');
    if (!(file instanceof File) || file.size === 0) return;
    try { await api('/v1/organization/institution/crest', { method: 'PUT', headers: { 'Content-Type': file.type }, body: file }); }
    catch (error) { setMessage(errorText(error, 'Não foi possível enviar o brasão.')); return; }
    formElement.reset();
    setCrestVersion(Date.now());
    setMessage('Brasão institucional atualizado e auditado.');
    await load();
    notifyChange('branding');
  }

  if (!data) return <section className="admin-panel"><h2>Configurações</h2><p>{message || 'Carregando cadastros…'}</p></section>;

  const filteredUsers = data.users
    .filter((user) => matchesSearch(searches.users, [user.name, user.login, user.registration, user.jobTitle, user.type === 'ADMIN' ? 'administrador' : 'usuário', user.active ? 'ativo' : 'inativo']))
    .sort((left, right) => (left.login ?? left.name).localeCompare(right.login ?? right.name, 'pt-BR'));
  const userPageCount = Math.max(1, Math.ceil(filteredUsers.length / userPageSize));
  const currentUserPage = Math.min(userPage, userPageCount);
  const visibleUsers = filteredUsers.slice((currentUserPage - 1) * userPageSize, currentUserPage * userPageSize);
  const firstVisibleUser = filteredUsers.length === 0 ? 0 : (currentUserPage - 1) * userPageSize + 1;
  const lastVisibleUser = Math.min(currentUserPage * userPageSize, filteredUsers.length);
  const filteredSecretariats = data.secretariats.filter((item) => matchesSearch(searches.secretariats, [item.name, secretariatAddress(item), item.active ? 'ativa' : 'inativa']));
  const secretariatPagination = paginate(filteredSecretariats, listPages.secretariats, listPageSizes.secretariats);
  const filteredUnits = data.units.filter((item) => matchesSearch(searches.units, [item.name, item.acronym, data.secretariats.find((secretariat) => secretariat.id === item.secretariatId)?.name, unitSituationLabels[unitSituation(item)]]));
  const unitPagination = paginate(filteredUnits, listPages.units, listPageSizes.units);
  const moduleDescriptions: Record<ConfigurationModule, string> = { general: 'Dados da instituição, brasão e política de retenção usados nos documentos.', secretariats: 'Secretarias municipais e seus responsáveis.', units: 'Setores que enviam e recebem documentos.', users: 'Contas de acesso individuais dos servidores.', documentTypes: 'Tipos documentais, numeração e modelos de conteúdo.', consentTerms: 'Termo que todo usuário precisa aceitar para usar o sistema, com versões e registro de quem concordou.' };
  const moduleLabels: Record<ConfigurationModule, string> = { general: 'Geral', secretariats: 'Secretarias', units: 'Setores', users: 'Usuários', documentTypes: 'Tipos documentais', consentTerms: 'Termo de consentimento' };

  return (
    <section className="admin-panel" id="configuracoes">
      <PageHeader section="Configurações" title={moduleLabels[activeModule]} description={moduleDescriptions[activeModule]} actions={<p className="page-stats"><span><b>{data.secretariats.length}</b> secretaria(s)</span><span><b>{data.units.length}</b> setor(es)</span><span><b>{data.users.length}</b> usuário(s)</span></p>} />
      {message && <p className="admin-message" role="status">{message}</p>}
      <div className="configuration-layout">
      {activeModule === 'documentTypes' && <DocumentTypeAdmin />}
      {activeModule === 'consentTerms' && <ConsentTermsAdmin />}
      {activeModule === 'general' && <div className="configuration-module">
        <div className="general-workspace"><div className="admin-grid single"><form className="institution-form" onSubmit={(event) => void saveInstitution(event)}>
          <div className="form-heading"><h3>Dados da instituição</h3><p>Identificação e endereço impressos no cabeçalho dos documentos.</p></div>
          <label className="span-2">Razão Social<input name="legalName" required minLength={2} maxLength={160} defaultValue={data.institution?.legalName ?? 'Prefeitura Municipal de Paraíba do Sul'} /></label>
          <label className="span-2">CNPJ<input name="taxId" required inputMode="numeric" maxLength={18} placeholder="00.000.000/0000-00" defaultValue={formatCnpj(data.institution?.taxId ?? '')} onChange={(event) => { event.currentTarget.value = formatCnpj(event.currentTarget.value); }} /></label>
          <label className="span-2">Logradouro<input name="street" required maxLength={160} defaultValue={data.institution?.street ?? ''} /></label>
          <label>Número<input name="number" required maxLength={20} defaultValue={data.institution?.number ?? ''} /></label>
          <label>Complemento<input name="complement" maxLength={120} defaultValue={data.institution?.complement ?? ''} /></label>
          <label className="span-2">Bairro<input name="district" required maxLength={160} defaultValue={data.institution?.district ?? ''} /></label>
          <label>Cidade<input name="city" required maxLength={160} defaultValue={data.institution?.city ?? 'Paraíba do Sul'} /></label>
          <label>UF<select name="state" required defaultValue={data.institution?.state ?? 'RJ'}>{brazilianStates.map(([code, name]) => <option key={code} value={code}>{code} - {name}</option>)}</select></label>
          <label>CEP<input name="postalCode" required inputMode="numeric" maxLength={9} placeholder="00000-000" defaultValue={formatPostalCode(data.institution?.postalCode ?? '')} onChange={(event) => { event.currentTarget.value = formatPostalCode(event.currentTarget.value); }} /></label>
          <label>Telefone<input name="phone" required inputMode="tel" maxLength={15} placeholder="(00) 00000-0000" defaultValue={formatPhone(data.institution?.phone ?? '')} onChange={(event) => { event.currentTarget.value = formatPhone(event.currentTarget.value); }} /></label>
          <label className="span-2">E-mails institucionais<input name="emails" type="text" required placeholder="contato@prefeitura.gov.br, protocolo@prefeitura.gov.br" defaultValue={data.institution?.emails.join(', ') ?? ''} /><small>Separe múltiplos endereços por vírgula.</small></label>
          <label className="span-2">Site<input name="site" type="url" maxLength={300} placeholder="https://www.exemplo.gov.br" defaultValue={data.institution?.site ?? ''} /></label>
          <button type="submit">Salvar configurações gerais</button>
        </form></div>
        <div className="crest-settings"><div><h4>Brasão oficial</h4><p>PNG, JPEG ou WebP, com no máximo 2 MB.</p>{data.institution?.crestFileName && <img src={`${apiBase}/v1/institution/crest?v=${crestVersion}`} alt="Brasão institucional cadastrado" />}</div><form onSubmit={(event) => void uploadCrest(event)}><label>Arquivo do brasão<input name="crest" type="file" accept="image/png,image/jpeg,image/webp" required /></label><button type="submit" disabled={!data.institution}>{data.institution ? 'Enviar brasão' : 'Salve os dados gerais primeiro'}</button></form></div>
        <form className="retention-policy-form" onSubmit={(event) => void saveRetentionPolicy(event)}>
          <div className="retention-policy-heading"><div><h4>Política institucional de retenção</h4><p>Defina os prazos institucionais de conservação das informações.</p></div><span className={`status-badge ${data.retentionPolicy?.status === 'ACTIVE' ? 'active' : 'inactive'}`}>{data.retentionPolicy?.status === 'ACTIVE' ? 'Ativa' : 'Rascunho'}</span></div>
          <div className="retention-policy-basics">
            <label>Situação<select name="status" defaultValue={data.retentionPolicy?.status ?? 'DRAFT'}><option value="DRAFT">Rascunho</option><option value="ACTIVE">Ativa</option></select></label>
            <label>Início da vigência<input name="effectiveFrom" type="date" defaultValue={data.retentionPolicy?.effectiveFrom?.slice(0, 10) ?? ''} /></label>
          </div>
          <fieldset className="retention-periods">
            <legend>Prazos de retenção</legend>
            <label><span>Documentos e anexos</span><div className="retention-number"><input name="documentRetentionYears" type="number" min={1} max={100} defaultValue={data.retentionPolicy?.documentRetentionYears ?? ''} /><small>anos</small></div></label>
            <label><span>Auditoria administrativa</span><div className="retention-number"><input name="auditRetentionYears" type="number" min={1} max={100} defaultValue={data.retentionPolicy?.auditRetentionYears ?? ''} /><small>anos</small></div></label>
            <label><span>Eventos de autenticação</span><div className="retention-number"><input name="authenticationRetentionDays" type="number" min={30} max={3650} defaultValue={data.retentionPolicy?.authenticationRetentionDays ?? ''} /><small>dias</small></div></label>
            <label><span>Sessões encerradas</span><div className="retention-number"><input name="sessionRetentionDays" type="number" min={1} max={365} defaultValue={data.retentionPolicy?.sessionRetentionDays ?? ''} /><small>dias</small></div></label>
            <label><span>Backups criptografados</span><div className="retention-number"><input name="backupRetentionDays" type="number" min={7} max={3650} defaultValue={data.retentionPolicy?.backupRetentionDays ?? ''} /><small>dias</small></div></label>
          </fieldset>
          <label className="retention-legal-basis">Fundamento legal ou ato de aprovação<textarea name="legalBasis" rows={4} maxLength={2000} defaultValue={data.retentionPolicy?.legalBasis ?? ''} placeholder="Informe a norma, o ato administrativo ou a justificativa aprovada." /></label>
          <div className="retention-notice"><strong>Exclusão automática desabilitada</strong><p>Os prazos são declarativos. Nenhum documento, anexo ou evento será apagado automaticamente pelo sistema.</p></div>
          <button className="retention-submit" type="submit">Salvar política de retenção</button>
        </form></div>
      </div>}

      {activeModule === 'secretariats' && <div className="configuration-module">
        <div className="configuration-workspace records-only"><div className="records-panel tabular-records"><div className="records-heading user-records-heading"><div><h3>Secretarias cadastradas</h3><small>{filteredSecretariats.length} resultado(s)</small></div><button type="button" className="page-action" onClick={() => { setCreateRecordError(''); setCreatingRecord('secretariats'); }}>Cadastrar nova secretaria</button></div><TableToolbar pageSize={listPageSizes.secretariats} onPageSizeChange={(value) => setListPageSize('secretariats', value)} search={searches.secretariats} onSearchChange={(value) => setModuleSearch('secretariats', value)} searchLabel="Nome ou situação" />
        <div className="data-table-wrap"><table className="data-table"><thead><tr><th>Ações</th><th>Secretaria</th><th>Endereço no rodapé</th><th>Situação</th></tr></thead><tbody>{secretariatPagination.items.length === 0 ? <tr><td colSpan={4} className="table-empty">Nenhuma secretaria encontrada.</td></tr> : secretariatPagination.items.map((item) => <tr key={item.id}><td><button type="button" className="edit-button" onClick={() => setEditingSecretariat(item)}>Editar</button></td><td><strong>{item.name}</strong></td><td>{secretariatAddress(item) ?? <span className="muted-text">Da prefeitura</span>}</td><td><span className={`status-badge ${item.active ? 'active' : 'inactive'}`}>{item.active ? 'Ativa' : 'Inativa'}</span></td></tr>)}</tbody></table></div><TableFooter first={secretariatPagination.first} last={secretariatPagination.last} total={filteredSecretariats.length} page={secretariatPagination.page} pageCount={secretariatPagination.pageCount} onPageChange={(page) => setListPages((current) => ({ ...current, secretariats: page }))} /></div></div>
      </div>}

      {activeModule === 'units' && <div className="configuration-module">
        <div className="configuration-workspace records-only"><div className="records-panel tabular-records"><div className="records-heading user-records-heading"><div><h3>Setores cadastrados</h3><small>{filteredUnits.length} resultado(s)</small></div><button type="button" className="page-action" onClick={() => { setCreateRecordError(''); setCreatingRecord('units'); }}>Cadastrar novo setor</button></div><TableToolbar pageSize={listPageSizes.units} onPageSizeChange={(value) => setListPageSize('units', value)} search={searches.units} onSearchChange={(value) => setModuleSearch('units', value)} searchLabel="Setor, sigla, secretaria ou situação" />
        <div className="data-table-wrap"><table className="data-table"><thead><tr><th>Ações</th><th>Sigla</th><th>Setor</th><th>Secretaria</th><th>Situação</th></tr></thead><tbody>{unitPagination.items.length === 0 ? <tr><td colSpan={5} className="table-empty">Nenhum setor encontrado.</td></tr> : unitPagination.items.map((item) => <tr key={item.id}><td><button type="button" className="edit-button" onClick={() => setEditingUnit(item)}>Editar</button></td><td>{item.acronym ?? '—'}</td><td><strong>{item.name}</strong></td><td>{data.secretariats.find((secretariat) => secretariat.id === item.secretariatId)?.name ?? '—'}</td><td><span className={`status-badge ${unitSituation(item) === 'active' ? 'active' : unitSituation(item) === 'readOnly' ? 'read-only' : 'inactive'}`}>{unitSituationLabels[unitSituation(item)]}</span></td></tr>)}</tbody></table></div><TableFooter first={unitPagination.first} last={unitPagination.last} total={filteredUnits.length} page={unitPagination.page} pageCount={unitPagination.pageCount} onPageChange={(page) => setListPages((current) => ({ ...current, units: page }))} /></div></div>
      </div>}

      {activeModule === 'users' && <div className="configuration-module">
        <div className="configuration-workspace records-only"><div className="records-panel user-records">{canManageUsers && <div className="records-heading user-records-heading"><div><h3>Usuários cadastrados</h3><small>{filteredUsers.length} resultado(s)</small></div><button type="button" className="page-action" onClick={() => { setNewUserName(''); setNewUserLogin(''); setCreateUserError(''); setCreatingUser(true); }}>Cadastrar novo usuário</button></div>}<TableToolbar pageSize={userPageSize} onPageSizeChange={(value) => { setUserPageSize(value); setUserPage(1); }} search={searches.users} onSearchChange={(value) => setModuleSearch('users', value)} searchLabel="Login, nome, cargo ou situação" />
        <div className="data-table-wrap"><table className="data-table"><thead><tr><th aria-label="Ações">Ações</th><th>Login</th><th>Nome</th><th>Situação</th><th>Tipo</th></tr></thead><tbody>{visibleUsers.length === 0 ? <tr><td colSpan={5} className="table-empty">Nenhum usuário encontrado.</td></tr> : visibleUsers.map((user) => <tr key={user.id}><td><div className="table-actions">{canManageUsers && <button type="button" className="edit-button" onClick={() => setEditingUser(user)}>Editar</button>}{canManageUsers && user.id !== currentUserId && <button type="button" className="reset-password-button" onClick={() => setAccessResetConfirmation({ user, kind: 'password' })}>Redefinir senha</button>}{canManageMemberships && <button type="button" className="reset-password-button" onClick={() => { setMembershipError(''); setMembershipsUser(user); }}>Vínculos</button>}{canManagePermissions && (user.id !== currentUserId || user.type === 'ADMIN') && <button type="button" className="reset-password-button permissions-button" onClick={() => { const memberships = data.memberships.filter((membership) => membership.userId === user.id); const initial = memberships.find((membership) => membership.unitId === currentUnitId) ?? memberships.find((membership) => membership.active) ?? memberships[0]; setPermissionSearch(''); setPermissionsUnitId(initial?.unitId ?? ''); setPermissionsUser(user); }}>Permissões</button>}</div></td><td>{user.login ?? '—'}</td><td><strong>{user.name}</strong><small>{user.jobTitle ?? 'Cargo não informado'}</small></td><td><span className={`status-badge ${user.active ? 'active' : 'inactive'}`}>{user.active ? 'Ativo' : 'Inativo'}</span></td><td>{user.type === 'ADMIN' ? 'Administrador' : 'Usuário'}</td></tr>)}</tbody></table></div>
        <TableFooter first={firstVisibleUser} last={lastVisibleUser} total={filteredUsers.length} page={currentUserPage} pageCount={userPageCount} onPageChange={setUserPage} />
        </div></div>
      </div>}

      </div>

      {editingSecretariat && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setEditingSecretariat(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="edit-secretariat-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro de secretaria</p><h3 id="edit-secretariat-title">Editar secretaria</h3></div><button type="button" aria-label="Fechar edição" onClick={() => setEditingSecretariat(null)}>×</button></div><form onSubmit={(event) => void updateSecretariat(event)}>
        <label>Nome<input name="name" required minLength={2} maxLength={160} defaultValue={editingSecretariat.name} /></label><SecretariatContactFields secretariat={editingSecretariat} /><label>Situação<select name="active" defaultValue={String(editingSecretariat.active)}><option value="true">Ativa</option><option value="false">Inativa</option></select></label><div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setEditingSecretariat(null)}>Cancelar</button><button type="submit">Salvar alterações</button></div>
      </form></section></div>}

      {editingUnit && <div className="modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setEditingUnit(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="edit-unit-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro de setor</p><h3 id="edit-unit-title">Editar setor</h3></div><button type="button" aria-label="Fechar edição" onClick={() => setEditingUnit(null)}>×</button></div><form onSubmit={(event) => void updateUnit(event)}>
        <label>Secretaria<SearchSelect name="secretariatId" required defaultValue={editingUnit.secretariatId} placeholder="Digite para buscar a secretaria" options={data.secretariats.filter((item) => item.active || item.id === editingUnit.secretariatId).map((item) => ({ value: item.id, label: item.name }))} /></label><label>Nome<input name="name" required minLength={2} maxLength={160} defaultValue={editingUnit.name} /></label><label>Sigla<input name="acronym" minLength={2} maxLength={20} defaultValue={editingUnit.acronym ?? ''} /></label><label>Situação<select name="situation" defaultValue={unitSituation(editingUnit)}><option value="active">Ativo</option><option value="readOnly">Apenas leitura</option><option value="inactive">Inativo</option></select></label><p className="profile-help">Em <strong>Apenas leitura</strong>, o setor consulta somente os documentos que já recebeu ou enviou: não envia, não recebe e não assina novos documentos.</p><div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setEditingUnit(null)}>Cancelar</button><button type="submit">Salvar alterações</button></div>
      </form></section></div>}

      {membershipsUser && (() => {
        const unitLabel = (unitId: string) => { const item = data.units.find((candidate) => candidate.id === unitId); const secretariat = data.secretariats.find((candidate) => candidate.id === item?.secretariatId); return `${secretariat?.name ?? '—'} / ${item?.name ?? '—'}`; };
        const userMemberships = data.memberships.filter((membership) => membership.userId === membershipsUser.id).sort((a, b) => Number(b.active) - Number(a.active) || unitLabel(a.unitId).localeCompare(unitLabel(b.unitId), 'pt-BR'));
        const availableUnits = data.units.filter((unit) => unit.active && !userMemberships.some((membership) => membership.unitId === unit.id)).sort((a, b) => unitLabel(a.id).localeCompare(unitLabel(b.id), 'pt-BR'));
        const close = () => setMembershipsUser(null);
        const userId = membershipsUser.id;
        return <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) close(); }} onKeyDown={(event) => { if (event.key === 'Escape') close(); }}><section className="edit-modal permissions-modal memberships-modal" role="dialog" aria-modal="true" aria-labelledby="memberships-title">
          <div className="modal-heading"><div><p className="eyebrow">Vínculos do usuário</p><h3 id="memberships-title">{membershipsUser.name}</h3><small>{membershipsUser.login ?? 'Sem login'} · {userMemberships.filter((membership) => membership.active).length} vínculo(s) ativo(s)</small></div><button type="button" aria-label="Fechar vínculos" onClick={close}>×</button></div><div className="permissions-body">
          <p className="profile-help">Vínculos nunca são excluídos: podem ser inativados e reativados, preservando o histórico. Todo novo vínculo recebe só as permissões básicas de comunicação.</p>
          {membershipError && <p className="profile-help permission-warning" role="alert">{membershipError}</p>}
          {userMemberships.length === 0 ? <p className="profile-help">Este usuário ainda não está vinculado a nenhum setor.</p> : <ul className="membership-list" aria-label="Setores vinculados">{userMemberships.map((membership) => <li key={membership.unitId} className={membership.active ? undefined : 'inactive'}>
            <div><strong>{unitLabel(membership.unitId)}</strong><span className="membership-badges">{membership.isDefault && <em className="permission-tag">Setor padrão</em>}<span className={`status-badge ${membership.active ? 'active' : 'inactive'}`}>{membership.active ? 'Ativo' : 'Inativo'}</span>{membership.unitId === currentUnitId && userId === currentUserId && <em className="permission-tag admin">Seu acesso atual</em>}</span></div>
            <div className="membership-actions">
              {membership.active && !membership.isDefault && <button type="button" className="reset-password-button" disabled={membershipSaving} onClick={() => void saveMembership({ method: 'PUT', body: { userId, unitId: membership.unitId, isDefault: true, active: true } }, 'Setor padrão atualizado e registrado na auditoria.')}>Tornar padrão</button>}
              <button type="button" className="reset-password-button" disabled={membershipSaving || (membership.active && membership.unitId === currentUnitId && userId === currentUserId)} title={membership.active && membership.unitId === currentUnitId && userId === currentUserId ? 'Não é possível inativar o seu acesso atual' : undefined} onClick={() => void saveMembership({ method: 'PUT', body: { userId, unitId: membership.unitId, isDefault: membership.active ? false : membership.isDefault, active: !membership.active } }, membership.active ? 'Vínculo inativado sem excluir o histórico.' : 'Vínculo reativado com as permissões que já possuía.')}>{membership.active ? 'Inativar' : 'Reativar'}</button>
            </div>
          </li>)}</ul>}
          <form className="membership-add" onSubmit={(event) => { event.preventDefault(); const formElement = event.currentTarget; const form = new FormData(formElement); void saveMembership({ method: 'POST', body: { userId, unitId: String(form.get('unitId')), isDefault: form.get('isDefault') === 'on' } }, 'Vínculo criado com as permissões básicas e registrado na auditoria.').then((saved) => { if (saved) formElement.reset(); }); }}>
            <h4>Vincular a outro setor</h4>
            {availableUnits.length === 0 ? <p className="profile-help">O usuário já está vinculado a todos os setores ativos.</p> : <><label>Secretaria / setor<SearchSelect name="unitId" required placeholder="Digite para buscar o setor" options={availableUnits.map((unit) => ({ value: unit.id, label: unitLabel(unit.id) }))} /></label>
            <label className="check-field"><input name="isDefault" type="checkbox" /> Tornar este o setor padrão</label>
            <button type="submit" disabled={membershipSaving}>Vincular</button></>}
          </form>
          <div className="modal-actions"><button type="button" onClick={close}>Concluir</button></div>
        </div></section></div>;
      })()}
      {permissionsUser && (() => {
        const unitLabel = (unitId: string) => { const item = data.units.find((candidate) => candidate.id === unitId); const secretariat = data.secretariats.find((candidate) => candidate.id === item?.secretariatId); return `${secretariat?.name ?? '—'} / ${item?.name ?? '—'}`; };
        const userMemberships = data.memberships.filter((membership) => membership.userId === permissionsUser.id).sort((a, b) => Number(b.active) - Number(a.active) || unitLabel(a.unitId).localeCompare(unitLabel(b.unitId), 'pt-BR'));
        const selectedMembership = userMemberships.find((membership) => membership.unitId === permissionsUnitId);
        const isAdminAccount = permissionsUser.type === 'ADMIN';
        const visiblePermissions = data.permissions.filter((permission) => matchesSearch(permissionSearch, [permission.name, permission.code, permission.description, permission.category]));
        const categories = [...new Set(visiblePermissions.map((permission) => permission.category))];
        const grantedCount = data.permissionGrants.filter((grant) => grant.userId === permissionsUser.id && grant.unitId === permissionsUnitId).length;
        return <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setPermissionsUser(null); }} onKeyDown={(event) => { if (event.key === 'Escape') setPermissionsUser(null); }}><section className="edit-modal permissions-modal" role="dialog" aria-modal="true" aria-labelledby="permissions-title">
          <div className="modal-heading"><div><p className="eyebrow">Permissões do usuário</p><h3 id="permissions-title">{permissionsUser.name}</h3><small>{permissionsUser.login ?? 'Sem login'}{selectedMembership ? ` · ${grantedCount} permissão(ões) concedida(s) neste setor` : ''}</small></div><button type="button" aria-label="Fechar permissões" onClick={() => setPermissionsUser(null)}>×</button></div><div className="permissions-body">
          <p className="profile-help">As permissões valem por setor. Todo vínculo começa só com as permissões básicas de comunicação; as alterações são salvas na hora e registradas na auditoria.</p>
          {userMemberships.length === 0 ? <p className="profile-help permission-warning">Este usuário ainda não está vinculado a nenhum setor. Crie o vínculo pelo botão Vínculos para conceder permissões.</p> : <label className="permission-unit">Secretaria / setor<SearchSelect value={permissionsUnitId} onChange={setPermissionsUnitId} placeholder="Digite para buscar o setor" options={userMemberships.map((membership) => ({ value: membership.unitId, label: `${unitLabel(membership.unitId)}${membership.active ? '' : ' (vínculo inativo)'}${membership.unitId === currentUnitId ? ' — seu setor ativo' : ''}` }))} /></label>}
          {selectedMembership && !selectedMembership.active && <p className="profile-help permission-warning">O vínculo com este setor está inativo: as permissões ficam guardadas, mas só valem quando o vínculo for reativado.</p>}
          {permissionsUser.id === currentUserId && <p className="profile-help">Estas são as suas próprias permissões. Como administrador, você pode ajustá-las em qualquer vínculo. Mudanças no setor ativo valem imediatamente; se retirar a permissão "Permissões" do setor ativo, você deixa de acessar esta tela nele.</p>}
          {!isAdminAccount && <p className="profile-help">Permissões administrativas exigem conta do tipo Administrador, com autenticação em dois fatores. Altere o tipo da conta em Editar para concedê-las.</p>}
          {selectedMembership && <><SearchField value={permissionSearch} onChange={setPermissionSearch} label="Nome, código ou descrição da permissão" />
          <div className="permission-list">
            {categories.length === 0 && <p className="profile-help">Nenhuma permissão encontrada.</p>}
            {categories.map((category) => <fieldset key={category} className="permission-group"><legend>{category}</legend>{visiblePermissions.filter((permission) => permission.category === category).map((permission) => {
              const granted = data.permissionGrants.some((grant) => grant.userId === permissionsUser.id && grant.unitId === permissionsUnitId && grant.permissionCode === permission.code);
              const blocked = !granted && permission.administrative && !isAdminAccount;
              return <label key={permission.id} className="permission-item"><input type="checkbox" checked={granted} disabled={blocked} onChange={(event) => void changePermission(permission.code, event.target.checked)} /><span><strong>{permission.name}{permission.basic && <em className="permission-tag">Básica</em>}{permission.administrative && <em className="permission-tag admin">Administrativa</em>}</strong><small>{permission.description}</small></span></label>;
            })}</fieldset>)}
          </div></>}
          <div className="modal-actions"><button type="button" onClick={() => setPermissionsUser(null)}>Concluir</button></div>
        </div></section></div>;
      })()}
      {creatingRecord === 'secretariats' && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setCreatingRecord(null); }} onKeyDown={(event) => { if (event.key === 'Escape') setCreatingRecord(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="create-secretariats-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro</p><h3 id="create-secretariats-title">Nova secretaria</h3></div><button type="button" aria-label="Fechar cadastro" onClick={() => setCreatingRecord(null)}>×</button></div><form onSubmit={(event) => void createRecord(event, 'secretariats', (form) => ({ name: form.get('name'), ...secretariatContact(form) }), 'Secretaria cadastrada e registrada na auditoria.', 'Não foi possível cadastrar a secretaria.')}>
        <label>Nome<input name="name" required minLength={2} maxLength={160} /></label>
        <SecretariatContactFields />
        {createRecordError && <p className="profile-help permission-warning" role="alert">{createRecordError}</p>}
        <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setCreatingRecord(null)}>Cancelar</button><button type="submit" disabled={createRecordSaving}>{createRecordSaving ? 'Cadastrando…' : 'Cadastrar secretaria'}</button></div>
      </form></section></div>}
      {creatingRecord === 'units' && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setCreatingRecord(null); }} onKeyDown={(event) => { if (event.key === 'Escape') setCreatingRecord(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="create-units-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro</p><h3 id="create-units-title">Novo setor</h3></div><button type="button" aria-label="Fechar cadastro" onClick={() => setCreatingRecord(null)}>×</button></div><form onSubmit={(event) => void createRecord(event, 'units', (form) => ({ secretariatId: form.get('secretariatId'), name: form.get('name'), acronym: form.get('acronym') || undefined }), 'Setor cadastrado e registrado na auditoria.', 'Não foi possível cadastrar o setor.')}>
        <label>Secretaria<SearchSelect name="secretariatId" required placeholder="Digite para buscar a secretaria" options={data.secretariats.filter((item) => item.active).map((item) => ({ value: item.id, label: item.name }))} /></label><label>Nome<input name="name" required minLength={2} maxLength={160} /></label><label>Sigla<input name="acronym" minLength={2} maxLength={20} /></label>
        {createRecordError && <p className="profile-help permission-warning" role="alert">{createRecordError}</p>}
        <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setCreatingRecord(null)}>Cancelar</button><button type="submit" disabled={createRecordSaving}>{createRecordSaving ? 'Cadastrando…' : 'Cadastrar setor'}</button></div>
      </form></section></div>}
      {creatingUser && <div className="modal-backdrop blurred-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setCreatingUser(false); }} onKeyDown={(event) => { if (event.key === 'Escape') setCreatingUser(false); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="create-user-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro de usuário</p><h3 id="create-user-title">Novo usuário</h3></div><button type="button" aria-label="Fechar cadastro" onClick={() => setCreatingUser(false)}>×</button></div><form className="create-user-form" onSubmit={(event) => void createUser(event)}>
        <label>Nome<input name="name" required minLength={2} maxLength={160} value={newUserName} onChange={(event) => { setNewUserName(event.target.value); setNewUserLogin(loginFromName(event.target.value)); }} /></label><label>Login<input name="login" required minLength={3} maxLength={80} pattern="[a-z0-9]+\.[a-z0-9]+" value={newUserLogin} onChange={(event) => setNewUserLogin(event.target.value.toLowerCase())} placeholder="joao.silva" autoComplete="off" /></label><label>CPF<input name="cpf" required inputMode="numeric" placeholder="000.000.000-00" maxLength={14} onChange={(event) => { event.currentTarget.value = formatCpf(event.currentTarget.value); }} /></label><label>Cargo<input name="jobTitle" required minLength={2} maxLength={120} /></label><label>E-mail (opcional)<input name="email" type="email" maxLength={254} /></label><label>Matrícula (opcional)<input name="registration" maxLength={40} /></label><label>Situação<select name="active" defaultValue="true"><option value="true">Ativo</option><option value="false">Inativo</option></select></label><label>Tipo<select name="type" defaultValue="USER"><option value="USER">Usuário</option><option value="ADMIN">Administrador</option></select></label><p className="profile-help">Senha inicial: <strong>Mudar@123!</strong>. No primeiro acesso, o usuário será obrigado a definir uma senha pessoal.</p>
        {createUserError && <p className="profile-help permission-warning" role="alert">{createUserError}</p>}
        <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setCreatingUser(false)}>Cancelar</button><button type="submit" disabled={createUserSaving}>{createUserSaving ? 'Cadastrando…' : 'Cadastrar usuário'}</button></div>
      </form></section></div>}
      {editingUser && <div className="modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setEditingUser(null); }}><section className="edit-modal" role="dialog" aria-modal="true" aria-labelledby="edit-user-title"><div className="modal-heading"><div><p className="eyebrow">Cadastro de usuário</p><h3 id="edit-user-title">Editar usuário</h3></div><button type="button" aria-label="Fechar edição" onClick={() => setEditingUser(null)}>×</button></div><form onSubmit={(event) => void updateUser(event)}>
        <label>Nome<input name="name" required minLength={2} maxLength={160} defaultValue={editingUser.name} /></label>
        <label>Login<input name="login" required minLength={3} maxLength={80} pattern="[a-z0-9]+\.[a-z0-9]+" defaultValue={editingUser.login ?? ''} /></label>
        <label>Cargo<input name="jobTitle" required minLength={2} maxLength={120} defaultValue={editingUser.jobTitle ?? ''} /></label>
        <label>E-mail (opcional)<input name="email" type="email" maxLength={254} defaultValue={editingUser.email ?? ''} /></label>
        <label>Matrícula (opcional)<input name="registration" maxLength={40} defaultValue={editingUser.registration ?? ''} /></label>
        <div className="modal-fields"><label>Situação<select name={editingUser.id === currentUserId ? undefined : 'active'} defaultValue={String(editingUser.active)} disabled={editingUser.id === currentUserId}><option value="true">Ativo</option><option value="false">Inativo</option></select></label><label>Tipo<select name={editingUser.id === currentUserId ? undefined : 'type'} defaultValue={editingUser.type} disabled={editingUser.id === currentUserId}><option value="USER">Usuário</option><option value="ADMIN">Administrador</option></select></label>{editingUser.id === currentUserId && <><input type="hidden" name="active" value={String(editingUser.active)} /><input type="hidden" name="type" value={editingUser.type} /></>}</div>
        {editingUser.id === currentUserId && <p className="profile-help">A situação e o tipo do seu próprio acesso administrativo não podem ser alterados.</p>}
        {editingUser.id !== currentUserId && editingUser.type === 'ADMIN' && <div className="account-reset-actions"><strong>Autenticação multifator</strong><p>A redefinição revoga todas as sessões e exige um novo cadastro do aplicativo autenticador.</p><button type="button" className="secondary-button" onClick={() => setAccessResetConfirmation({ user: editingUser, kind: 'mfa' })}>Redefinir MFA</button></div>}
        <div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setEditingUser(null)}>Cancelar</button><button type="submit">Salvar alterações</button></div>
      </form></section></div>}

      {accessResetConfirmation && <ConfirmationDialog
        title={accessResetConfirmation.kind === 'password' ? 'Redefinir senha do usuário' : 'Redefinir autenticação multifator'}
        message={accessResetConfirmation.kind === 'password' ? `A senha de ${accessResetConfirmation.user.name} voltará para o valor inicial Mudar@123!. Todas as sessões abertas serão encerradas e uma nova senha será exigida no próximo acesso.` : `O MFA de ${accessResetConfirmation.user.name} será removido. Todas as sessões abertas serão encerradas e o aplicativo autenticador deverá ser cadastrado novamente.`}
        confirmLabel={accessResetConfirmation.kind === 'password' ? 'Redefinir senha' : 'Redefinir MFA'}
        tone="warning"
        busy={resettingAccess}
        onCancel={() => setAccessResetConfirmation(null)}
        onConfirm={() => void confirmUserAccessReset()}
      />}
    </section>
  );
}
