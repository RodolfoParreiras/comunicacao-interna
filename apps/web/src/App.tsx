import { type FormEvent, type ReactNode, useEffect, useRef, useState } from 'react';
import { OrganizationAdmin, type ConfigurationModule } from './OrganizationAdmin';
import { Documents, NewDocument, SignatureValidator, SituationChip, type DocumentBox, type DocumentQuickFilter, type DocumentSituation } from './DocumentWorkspace';
import { Reports } from './Reports';
import { Audit } from './Audit';
import { Icon, type IconName } from './ui';
import { ApiError, api, clearApiCache, errorText, invalidate, onChange, onConsentRequired, onSessionExpired, onSessionRefresh } from './api';
import { ConsentAcceptance } from './ConsentTermsAdmin';
import { UnitSelectionModal } from './UnitSelectionModal';
import { clearLegacyAddress, initialNavigation, readNavigation, saveNavigation, validationCodeFromAddress, type NavigationState } from './navigation';

interface SessionUser {
  id: string;
  name: string;
  email: string | null;
  type: 'USER' | 'ADMIN';
  passwordResetRequired: boolean;
  mfaEnabled: boolean;
}

interface SessionResponse {
  user: SessionUser;
  currentUnitId: string | null;
  availableUnits: Array<{ id: string; name: string; secretariatName: string; isDefault: boolean; readOnly?: boolean }>;
  permissions: string[];
  expiresAt: string;
  pendingConsentTerm?: { id: string; version: number; title: string; content: string; publishedAt: string } | null;
}
interface Branding { legalName: string; stateName: string | null; crestUrl: string | null }

function PasswordField({ id, name, autoComplete, value, onChange, minLength, maxLength, placeholder }: { id: string; name: string; autoComplete: string; value?: string; onChange?: (value: string) => void; minLength?: number; maxLength: number; placeholder?: string }) {
  const [visible, setVisible] = useState(false);
  const [capsLock, setCapsLock] = useState(false);
  return <>
    <div className="auth-input">
      <KeyIcon />
      <input id={id} name={name} type={visible ? 'text' : 'password'} autoComplete={autoComplete} placeholder={placeholder} required minLength={minLength} maxLength={maxLength} {...(onChange ? { value, onChange: (event) => onChange(event.target.value) } : {})} onKeyUp={(event) => setCapsLock(event.getModifierState('CapsLock'))} onBlur={() => setCapsLock(false)} />
      <button className="auth-password-toggle" type="button" aria-label={visible ? 'Ocultar senha' : 'Mostrar senha'} aria-controls={id} aria-pressed={visible} onClick={() => setVisible((current) => !current)}><EyeIcon crossed={visible} /></button>
    </div>
    {capsLock && <p className="auth-caps-warning" role="status">Caps Lock está ativado.</p>}
  </>;
}

function PasswordChange({ branding, userName, onComplete, onLogout }: { branding: Branding; userName: string; onComplete: () => void; onLogout: () => void }) {
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [message, setMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const longEnough = password.length >= 8;
  const matches = confirmation.length > 0 && password === confirmation;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setMessage('');
    if (!longEnough || !matches) {
      setMessage(!longEnough ? 'A nova senha precisa ter pelo menos 8 caracteres.' : 'A confirmação não corresponde à nova senha.');
      return;
    }
    setSubmitting(true);
    try {
      await api('/v1/auth/password', { method: 'POST', body: { password, passwordConfirmation: confirmation } });
      onComplete();
    } catch (error) {
      setMessage(errorText(error, 'Não foi possível alterar a senha.'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout branding={branding}>
      <div className="auth-form" aria-labelledby="password-change-title">
        <p className="eyebrow">Segurança da conta</p>
        <h1 id="password-change-title">Defina sua nova senha</h1>
        <p className="auth-help">Olá, {userName}. Por segurança, substitua a senha inicial por uma senha pessoal antes de continuar.</p>
        <form onSubmit={submit} noValidate>
          <label htmlFor="new-password">Nova senha</label>
          <PasswordField id="new-password" name="password" autoComplete="new-password" minLength={8} maxLength={128} value={password} onChange={setPassword} />
          <label htmlFor="confirmation">Confirme a nova senha</label>
          <PasswordField id="confirmation" name="confirmation" autoComplete="new-password" minLength={8} maxLength={128} value={confirmation} onChange={setConfirmation} />
          <ul className="password-requirements" aria-label="Requisitos da senha">
            <li className={longEnough ? 'met' : undefined}>Pelo menos 8 caracteres</li>
            <li className={matches ? 'met' : undefined}>As duas senhas coincidem</li>
          </ul>
          {message && <p className="form-error" role="alert">{message}</p>}
          <button className="auth-submit" type="submit" disabled={submitting}>{submitting ? 'Salvando…' : 'Salvar nova senha'}</button>
          <button className="secondary-button" type="button" onClick={onLogout}>Sair</button>
        </form>
      </div>
    </AuthLayout>
  );
}

interface DashboardData {
  unread: number;
  awaitingAcknowledgement: number;
  dueSoon: number;
  overdue: number;
  drafts: number;
  awaitingSignature: number;
  upcomingDeadlines: Array<{ id: string; documentNumber: string | null; subject: string; typeName: string; originUnitName: string; deadline: string; overdue: boolean }>;
  pendingSignatures: Array<{ id: string; documentNumber: string | null; subject: string; typeName: string; originUnitName: string }>;
  recent: Array<{ id: string; documentNumber: string | null; subject: string; typeName: string; originUnitName: string; originSecretariatName: string; sentAt: string | null; deadline: string | null; viewed: boolean; acknowledged: boolean }>;
  notifications: Array<{ id: string; documentNumber: string | null; subject: string; typeName: string; originUnitName: string; sentAt: string | null; deadline: string | null; category: 'UNREAD' | 'DUE_SOON' | 'OVERDUE' | 'SIGNATURE_REQUESTED' }>;
}

function ChevronIcon({ expanded }: { expanded: boolean }) {
  return <svg className={`chevron-icon ${expanded ? 'expanded' : ''}`} aria-hidden="true" viewBox="0 0 20 20"><path d="m6 8 4 4 4-4" /></svg>;
}

function UserIcon() {
  return <svg aria-hidden="true" viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.25" /><path d="M5.75 19c.55-3.12 2.64-5 6.25-5s5.7 1.88 6.25 5" /></svg>;
}

function LogoutIcon() {
  return <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M10 5H6.75A1.75 1.75 0 0 0 5 6.75v10.5C5 18.22 5.78 19 6.75 19H10" /><path d="m15 8 4 4-4 4M9 12h10" /></svg>;
}

function BellIcon() { return <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M6.5 10a5.5 5.5 0 0 1 11 0c0 5 2 5.5 2 5.5h-15s2-.5 2-5.5Z" /><path d="M10 19h4" /></svg>; }

async function getSession(): Promise<SessionResponse | null> {
  try {
    return await api<SessionResponse>('/v1/auth/session');
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null;
    throw error;
  }
}
// Brasão estático (public/brasao.png): usado enquanto a API não responde ou se nenhum brasão foi enviado.
const staticCrestUrl = '/brasao.png';
const defaultBranding: Branding = { legalName: 'Prefeitura Municipal de Paraíba do Sul', stateName: 'Estado do Rio de Janeiro', crestUrl: staticCrestUrl };
/** Falha de rede ou erro do servidor (502/503/504 do proxy quando a API está fora do ar). */
function isServiceUnavailable(error: unknown) {
  return error instanceof ApiError && (error.status === 0 || error.status >= 500);
}
const AUTO_RETRY_SECONDS = 30;

function ServiceUnavailable({ onRetry }: { onRetry: () => Promise<void> }) {
  const [checking, setChecking] = useState(false);
  const [secondsLeft, setSecondsLeft] = useState(AUTO_RETRY_SECONDS);
  const checkingRef = useRef(false);
  async function retry() {
    if (checkingRef.current) return;
    checkingRef.current = true; setChecking(true);
    try { await onRetry(); } finally { checkingRef.current = false; setChecking(false); setSecondsLeft(AUTO_RETRY_SECONDS); }
  }
  useEffect(() => {
    const timer = window.setInterval(() => setSecondsLeft((current) => (checkingRef.current ? current : Math.max(0, current - 1))), 1000);
    return () => window.clearInterval(timer);
  }, []);
  useEffect(() => { if (secondsLeft === 0) void retry(); });
  return (
    <main className="unavailable-page">
      <img className="unavailable-crest" src={staticCrestUrl} alt="Brasão da Prefeitura" />
      <section className="unavailable-card" aria-labelledby="unavailable-title">
        <p className="eyebrow">Comunicação Interna</p>
        <h1 id="unavailable-title">Serviço temporariamente indisponível</h1>
        <p>O sistema está fora do ar ou em manutenção. Nenhum documento ou dado foi perdido. Tente novamente em alguns minutos.</p>
        <button type="button" className="unavailable-retry" disabled={checking} onClick={() => void retry()}>{checking ? 'Verificando…' : 'Tentar novamente'}</button>
        <small aria-live="polite">{checking ? 'Verificando a conexão com o servidor…' : `Nova tentativa automática em ${secondsLeft} s.`}</small>
        <footer>Prefeitura Municipal de Paraíba do Sul</footer>
      </section>
    </main>
  );
}
async function getBranding(): Promise<Branding> {
  try {
    const result = await api<Partial<Branding>>('/v1/institution/branding', { cacheMs: 5 * 60_000 });
    return { legalName: result.legalName || defaultBranding.legalName, stateName: result.stateName || defaultBranding.stateName, crestUrl: result.crestUrl || staticCrestUrl };
  } catch { return defaultBranding; }
}

function SignatureIcon() { return <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M12 3.5 5 6.25v5.2c0 4.3 2.9 7.6 7 9.05 4.1-1.45 7-4.75 7-9.05v-5.2L12 3.5Z" /><path d="m8.75 12.25 2.25 2.25 4.25-4.5" /></svg>; }
function KeyIcon() { return <svg aria-hidden="true" viewBox="0 0 24 24"><circle cx="8" cy="15" r="3.75" /><path d="m10.75 12.25 8-8M16 7l2.25 2.25M13.75 9.25l1.75 1.75" /></svg>; }
function EyeIcon({ crossed }: { crossed: boolean }) { return <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M2.75 12S6 5.75 12 5.75 21.25 12 21.25 12 18 18.25 12 18.25 2.75 12 2.75 12Z" /><circle cx="12" cy="12" r="2.75" />{crossed && <path d="m4 4 16 16" />}</svg>; }

function AuthLayout({ branding, children, wide = false }: { branding: Branding; children: ReactNode; wide?: boolean }) {
  return (
    <main className="auth-page">
      <aside className="auth-institution" aria-label="Brasão da Prefeitura">
        <div className="auth-crest">{branding.crestUrl ? <img src={branding.crestUrl} alt="Brasão da Prefeitura" /> : <span className="brand-mark">PS</span>}</div>
      </aside>
      <section className={`auth-panel ${wide ? 'wide' : ''}`}>
        <div className="auth-panel-content">{children}</div>
      </section>
    </main>
  );
}

function Login({ branding, onAuthenticated }: { branding: Branding; onAuthenticated: (session: SessionResponse) => void }) {
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [mfaRequired, setMfaRequired] = useState(false);
  const [credentials, setCredentials] = useState<{ login: string; password: string } | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    setSubmitting(true);
    const form = new FormData(event.currentTarget);
    const currentCredentials = credentials ?? { login: String(form.get('login') ?? ''), password: String(form.get('password') ?? '') };

    try {
      const result = await api<SessionResponse | { mfaRequired: true }>('/v1/auth/login', { method: 'POST', body: { ...currentCredentials, ...(mfaRequired ? { mfaCode: String(form.get('mfaCode') ?? '') } : {}) } });
      if ('mfaRequired' in result) {
        setCredentials(currentCredentials);
        setMfaRequired(true);
        return;
      }
      onAuthenticated(result);
    } catch (reason) {
      setError(errorText(reason, 'Não foi possível entrar.'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout branding={branding}>
      <div className="auth-form" aria-labelledby="login-title">
        <p className="eyebrow">{mfaRequired ? 'Etapa 2 de 2' : 'Acesso institucional'}</p>
        <h1 id="login-title">{mfaRequired ? 'Verificação em duas etapas' : 'Comunicação Interna'}</h1>
        {mfaRequired ? <p className="auth-help">Informe o código de 6 dígitos exibido no aplicativo autenticador.</p> : <p className="auth-municipality">{branding.legalName}</p>}

        <form onSubmit={submit}>
          {!mfaRequired && <>
            <label htmlFor="login">Login</label>
            <div className="auth-input"><UserIcon /><input id="login" name="login" type="text" autoComplete="username" placeholder="nome.sobrenome" autoCapitalize="none" spellCheck={false} required maxLength={80} /></div>
            <label htmlFor="password">Senha</label>
            <PasswordField id="password" name="password" autoComplete="current-password" maxLength={1024} placeholder="Digite sua senha" />
          </>}
          {mfaRequired && <><label htmlFor="mfa-code">Código de autenticação</label><input className="auth-code-input" id="mfa-code" name="mfaCode" type="text" inputMode="numeric" autoComplete="one-time-code" placeholder="000000" minLength={6} maxLength={16} autoFocus required /></>}
          {error && <p className="form-error" role="alert">{error}</p>}
          <button className="auth-submit" type="submit" disabled={submitting}>{submitting ? 'Verificando…' : mfaRequired ? 'Confirmar acesso' : 'Entrar'}</button>
          {mfaRequired && <button className="secondary-button" type="button" onClick={() => { setMfaRequired(false); setCredentials(null); setError(''); }}>Voltar</button>}
        </form>
        <p className="security-note"><SignatureIcon />Nunca compartilhe sua senha. A equipe de suporte não solicitará sua credencial.</p>
      </div>
    </AuthLayout>
  );
}

function MfaEnrollment({ branding, userName, onComplete, onLogout }: { branding: Branding; userName: string; onComplete: () => void; onLogout: () => void }) {
  const started = useRef(false);
  const [setup, setSetup] = useState<{ manualKey: string; qrCodeDataUrl: string } | null>(null);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    void api<{ manualKey: string; qrCodeDataUrl: string }>('/v1/auth/mfa/setup', { method: 'POST' })
      .then(setSetup)
      .catch((reason: unknown) => setError(errorText(reason, 'Não foi possível iniciar a configuração.')));
  }, []);
  async function confirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setSubmitting(true); setError('');
    const code = String(new FormData(event.currentTarget).get('code') ?? '');
    try {
      await api('/v1/auth/mfa/confirm', { method: 'POST', body: { code } });
      onComplete();
    } catch (reason) { setError(errorText(reason, 'Código inválido.')); } finally { setSubmitting(false); }
  }
  return <AuthLayout branding={branding} wide><div className="mfa-enrollment" aria-labelledby="mfa-title"><p className="eyebrow">Proteção administrativa</p><h1 id="mfa-title">Ative a verificação em duas etapas</h1><p className="login-help">Olá, {userName}. Contas administrativas precisam de um segundo fator para acessar o sistema.</p>{!setup && !error && <p>Preparando configuração segura…</p>}{setup && <><div className="mfa-setup"><img src={setup.qrCodeDataUrl} alt="QR Code para configurar o aplicativo autenticador" /><div><p>Leia o QR Code no seu aplicativo autenticador. Se necessário, use a chave:</p><code>{setup.manualKey}</code></div></div><form onSubmit={confirm}><label htmlFor="setup-code">Código de 6 dígitos</label><input id="setup-code" name="code" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required />{error && <p className="form-error" role="alert">{error}</p>}<button type="submit" disabled={submitting}>{submitting ? 'Confirmando…' : 'Ativar proteção'}</button><button className="secondary-button" type="button" onClick={onLogout}>Sair</button></form></>}{!setup && error && <><p className="form-error" role="alert">{error}</p><button type="button" onClick={() => window.location.reload()}>Tentar novamente</button><button className="secondary-button" type="button" onClick={onLogout}>Sair</button></>}</div></AuthLayout>;
}

const sidebarStorageKey = 'pmps.menu-lateral';
const compactQuery = '(max-width: 900px)';
// Em telas estreitas o menu lateral vira gaveta; nas largas, pode ser recolhido (preferência salva no navegador).
function useCompactViewport() {
  const [compact, setCompact] = useState(() => typeof window.matchMedia === 'function' && window.matchMedia(compactQuery).matches);
  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return;
    const media = window.matchMedia(compactQuery);
    const update = () => setCompact(media.matches);
    update(); media.addEventListener('change', update);
    return () => media.removeEventListener('change', update);
  }, []);
  return compact;
}

// Indicadores do setor ativo, compartilhados pelo menu lateral (contadores), sino e Início.
// Carregados ao entrar no setor, após alterações em documentos e a cada 2 minutos somente com a aba visível;
// trocar de tela não dispara novas consultas.
const dashboardRefreshMs = 120_000;
function useDashboardData(currentUnitId: string | null, enabled: boolean) {
  const [data, setData] = useState<DashboardData | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => { setData(null); setFailed(false); }, [currentUnitId]);
  useEffect(() => {
    if (!currentUnitId || !enabled) return;
    let active = true; let lastLoad = 0; let pending: number | undefined;
    const load = () => {
      window.clearTimeout(pending); pending = undefined;
      if (document.visibilityState === 'hidden') return;
      lastLoad = Date.now();
      void api<DashboardData>('/v1/documents-dashboard')
        .then((loaded) => { if (active) { setData(loaded); setFailed(false); } })
        .catch(() => { if (active) setFailed(true); });
    };
    // Várias alterações seguidas (assinar e enviar, por exemplo) resultam em uma única consulta.
    const scheduleLoad = () => { window.clearTimeout(pending); pending = window.setTimeout(load, 400); };
    const onVisible = () => { if (document.visibilityState === 'visible' && Date.now() - lastLoad >= dashboardRefreshMs) load(); };
    load();
    const interval = window.setInterval(load, dashboardRefreshMs);
    const stopListening = onChange('documents', scheduleLoad);
    document.addEventListener('visibilitychange', onVisible);
    return () => { active = false; window.clearTimeout(pending); window.clearInterval(interval); stopListening(); document.removeEventListener('visibilitychange', onVisible); };
  }, [currentUnitId, enabled]);
  return { data, failed };
}

function receivedSituation(item: { viewed: boolean; acknowledged: boolean; deadline: string | null }): DocumentSituation {
  if (!item.acknowledged && item.deadline && new Date(item.deadline) < new Date()) return 'OVERDUE';
  if (!item.viewed) return 'UNREAD';
  return item.acknowledged ? 'ACKNOWLEDGED' : 'ACKNOWLEDGEMENT_PENDING';
}

function DashboardHome({ userName, currentUnitName, readOnly, data, failed, onOpenBox, onOpenDocument }: { userName: string; currentUnitName: string; readOnly: boolean; data: DashboardData | null; failed: boolean; onOpenBox: (box: DocumentBox, quickFilter?: DocumentQuickFilter) => void; onOpenDocument: (id: string, box: DocumentBox) => void }) {
  const today = new Date().toLocaleDateString('pt-BR', { weekday: 'long', day: 'numeric', month: 'long' });
  const cards: Array<{ label: string; value: number | undefined; tone: string; icon: IconName; box: DocumentBox; quickFilter?: DocumentQuickFilter }> = [
    { label: 'Recebidos não lidos', value: data?.unread, tone: 'info', icon: 'mail', box: 'inbox', quickFilter: 'unread' },
    { label: 'Prazos vencidos', value: data?.overdue, tone: 'danger', icon: 'alert', box: 'inbox', quickFilter: 'overdue' },
    { label: 'Meus rascunhos', value: data?.drafts, tone: 'neutral', icon: 'draft', box: 'drafts' },
  ];
  const visibleCards = readOnly ? cards.filter((card) => card.box === 'inbox') : cards;
  return <>
    <section className="page-head" id="inicio"><div><p className="eyebrow">{today}</p><h1>Olá, {userName}</h1><p className="page-sub">Resumo do setor {currentUnitName}</p></div></section>
    {readOnly && <p className="page-notice read-only-notice" role="status"><strong>Setor em modo apenas leitura.</strong> É possível consultar os documentos já recebidos e enviados, mas este setor não envia, não recebe nem assina novos documentos.</p>}
    {failed && <p className="form-error" role="alert">Não foi possível carregar os indicadores.</p>}
    <section className="kpi-grid" aria-label="Indicadores documentais">{visibleCards.map((card) => <button type="button" key={card.label} className={`kpi-card ${card.tone}`} onClick={() => onOpenBox(card.box, card.quickFilter)}><span className="kpi-icon"><Icon name={card.icon} /></span><strong>{card.value ?? '—'}</strong><span className="kpi-label">{card.label}</span><span className="kpi-link">Ver documentos →</span></button>)}</section>
    <div className="home-grid">
      <section className="panel" aria-labelledby="recentes-titulo">
        <header className="panel-head"><h2 id="recentes-titulo">Últimos recebidos</h2><button type="button" className="link-button" onClick={() => onOpenBox('inbox')}>Ver todos</button></header>
        {data?.recent.length ? <div className="recent-list">{data.recent.map((item) => { const situation = receivedSituation(item); return <button type="button" key={item.id} className={situation === 'UNREAD' || situation === 'OVERDUE' ? 'unread' : undefined} onClick={() => onOpenDocument(item.id, 'inbox')}><span className="recent-flag" aria-hidden="true" /><span className="recent-body"><span className="recent-meta"><b>{item.documentNumber ?? 'Sem número'}</b><span>{item.typeName}</span><span>{item.originUnitName}</span></span><span className="recent-title">{item.subject}</span></span><SituationChip situation={situation} /></button>; })}</div> : <p className="panel-empty">{data ? 'Nenhum documento recebido neste setor.' : 'Carregando movimentação…'}</p>}
      </section>
      <div className="home-side">
        <section className="panel" aria-labelledby="prazos-titulo">
          <header className="panel-head"><h2 id="prazos-titulo">Próximos prazos</h2></header>
          {data?.upcomingDeadlines.length ? <ul className="deadline-list">{data.upcomingDeadlines.map((item) => { const deadline = new Date(item.deadline); return <li key={item.id}><button type="button" onClick={() => onOpenDocument(item.id, 'inbox')}><span className={`deadline-date ${item.overdue ? 'overdue' : ''}`}><b>{deadline.toLocaleDateString('pt-BR', { day: '2-digit' })}</b><small>{deadline.toLocaleDateString('pt-BR', { month: 'short' }).replace('.', '')}</small></span><span><strong>{item.subject}</strong><small>{item.typeName} {item.documentNumber ?? ''} · {item.originUnitName}{item.overdue ? ' · vencido' : ''}</small></span></button></li>; })}</ul> : <p className="panel-empty">{data ? 'Nenhum prazo pendente.' : 'Carregando prazos…'}</p>}
        </section>
        {!readOnly && <section className="panel" aria-labelledby="assinaturas-titulo">
          <header className="panel-head"><div><h2 id="assinaturas-titulo">Aguardando sua assinatura</h2><p className="panel-sub">Documentos de <strong>outros setores</strong> que pediram a assinatura do seu setor</p></div>{data && data.awaitingSignature > 0 && <span className="status-chip sign">{data.awaitingSignature}</span>}</header>
          {data?.pendingSignatures.length ? <ul className="deadline-list signature-list">{data.pendingSignatures.map((item) => <li key={item.id}><button type="button" onClick={() => onOpenDocument(item.id, 'signatures')}><span className="signature-origin" aria-hidden="true"><Icon name="building" /></span><span><small className="signature-from">Solicitado pelo setor <b>{item.originUnitName}</b></small><strong>{item.subject}</strong><small>{item.typeName}{item.documentNumber ? ` ${item.documentNumber}` : ''} · rascunho de outro setor</small></span></button></li>)}</ul> : <p className="panel-empty">{data ? 'Nenhum outro setor solicitou assinatura.' : 'Carregando…'}</p>}
        </section>}
      </div>
    </div>
  </>;
}

function NotificationCenter({ items, onOpenBox }: { items: DashboardData['notifications']; onOpenBox: (box: DocumentBox, quickFilter?: DocumentQuickFilter) => void }) {
  const [open, setOpen] = useState(false); const ref = useRef<HTMLDivElement>(null);
  useEffect(() => { const close = (event: PointerEvent) => { if (!ref.current?.contains(event.target as Node)) setOpen(false); }; document.addEventListener('pointerdown', close); return () => document.removeEventListener('pointerdown', close); }, []);
  const openNotification = (category: DashboardData['notifications'][number]['category']) => { setOpen(false); if (category === 'SIGNATURE_REQUESTED') onOpenBox('signatures'); else onOpenBox('inbox', category === 'UNREAD' ? 'unread' : category === 'DUE_SOON' ? 'dueSoon' : 'overdue'); };
  return <div className={`notification-center ${open ? 'open' : ''}`} ref={ref}><button type="button" className="notification-trigger" aria-label="Abrir notificações" aria-haspopup="menu" aria-expanded={open} onClick={() => setOpen((value) => !value)}><BellIcon />{items.length > 0 && <b>{items.length > 9 ? '9+' : items.length}</b>}</button>{open && <div className="notification-popover" role="menu"><header><strong>Notificações</strong><small>Setor atual</small></header>{items.length ? items.map((item) => <button type="button" role="menuitem" key={`${item.id}-${item.category}`} onClick={() => openNotification(item.category)}><span><strong>{item.subject}</strong><small>{item.typeName} {item.documentNumber ?? ''} · {item.originUnitName}</small></span><b className={item.category.toLowerCase()}>{item.category === 'UNREAD' ? 'Não lido' : item.category === 'DUE_SOON' ? 'Prazo próximo' : item.category === 'SIGNATURE_REQUESTED' ? 'Assinar' : 'Vencido'}</b></button>) : <p>Nenhuma pendência no momento.</p>}</div>}</div>;
}

function Dashboard({ session, branding, onLogout, onSwitchUnit }: { session: SessionResponse; branding: Branding; onLogout: () => void; onSwitchUnit: (unitId: string) => Promise<boolean> }) {
  const canReadDocuments = session.permissions.includes('document.read');
  const canCreateDocuments = session.permissions.includes('document.create');
  const configurationAccess: Record<ConfigurationModule, boolean> = {
    general: session.permissions.includes('institution.manage'),
    secretariats: session.permissions.includes('secretariats.manage'),
    units: session.permissions.includes('units.manage'),
    // Usuários também é a tela onde se gerenciam vínculos e permissões (botões em cada linha).
    users: ['users.manage', 'memberships.manage', 'permissions.manage'].some((permission) => session.permissions.includes(permission)),
    documentTypes: session.permissions.includes('document_types.manage'),
    consentTerms: session.permissions.includes('consent_terms.manage'),
  };
  const canManageOrganization = Object.values(configurationAccess).some(Boolean);
  const canViewReports = session.permissions.includes('reports.unit');
  const canViewAudit = session.permissions.includes('audit.read');
  // Navegação guardada no histórico do navegador, nunca na URL (ver navigation.ts).
  const [navigation, setNavigation] = useState<NavigationState>(() => readNavigation());
  const { view, box: documentBox, quickFilter: documentQuickFilter, documentId: openingDocumentId, editingDocumentId, module: configurationModule } = navigation;
  const [menuOpen, setMenuOpen] = useState(false);
  const compactViewport = useCompactViewport();
  const [sidebarHidden, setSidebarHidden] = useState(() => { try { return window.localStorage.getItem(sidebarStorageKey) === 'fechado'; } catch { return false; } });
  const sidebarVisible = compactViewport ? menuOpen : !sidebarHidden;
  const setSidebarVisible = (visible: boolean) => {
    if (compactViewport) { setMenuOpen(visible); return; }
    setSidebarHidden(!visible);
    try { window.localStorage.setItem(sidebarStorageKey, visible ? 'aberto' : 'fechado'); } catch { /* preferência apenas local */ }
  };
  const [searchText, setSearchText] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [searchKey, setSearchKey] = useState(0);
  const [settingsExpanded, setSettingsExpanded] = useState(view === 'settings');
  const [userMenuOpen, setUserMenuOpen] = useState(false);
  const [unitMenuOpen, setUnitMenuOpen] = useState(false);
  const [switchingUnitId, setSwitchingUnitId] = useState<string | null>(null);
  const userMenuRef = useRef<HTMLDivElement>(null);
  const displayedUserName = session.user.name.trim().split(/\s+/)[0] || session.user.name;
  const initials = session.user.name.trim().split(/\s+/).filter(Boolean).map((part) => part[0]).filter((_, index, all) => index === 0 || index === all.length - 1).join('').toUpperCase() || 'U';
  const currentUnit = session.availableUnits.find((unit) => unit.id === session.currentUnitId);
  const readOnlyUnit = currentUnit?.readOnly === true;
  const { data: dashboard, failed: dashboardFailed } = useDashboardData(session.currentUnitId, canReadDocuments);
  const settingsModules: Array<[ConfigurationModule, string]> = [['general', 'Geral'], ['secretariats', 'Secretarias'], ['units', 'Setores'], ['users', 'Usuários'], ['documentTypes', 'Tipos documentais'], ['consentTerms', 'Termo de consentimento']];
  const allowedSettingsModules = settingsModules.filter(([module]) => configurationAccess[module]);
  // Cada submódulo exige a própria permissão; um módulo não autorizado cai no primeiro permitido.
  const visibleConfigurationModule: ConfigurationModule = configurationAccess[configurationModule] ? configurationModule : allowedSettingsModules[0]?.[0] ?? 'general';
  const go = (next: NavigationState, replace = false) => { setNavigation(next); saveNavigation(next, replace); setMenuOpen(false); };
  const navigate = (nextView: 'home' | 'reports' | 'audit' | 'newDocument') => go({ ...navigation, view: nextView, documentId: undefined, editingDocumentId: undefined });
  const goHome = () => { setUserMenuOpen(false); setUnitMenuOpen(false); navigate('home'); document.documentElement.scrollTop = 0; };
  const openDocumentBox = (box: DocumentBox, quickFilter?: DocumentQuickFilter) => go({ ...navigation, view: 'documents', box, quickFilter, documentId: undefined, editingDocumentId: undefined });
  const openDocument = (id: string, box: DocumentBox) => { go({ ...navigation, view: 'documents', box, quickFilter: undefined, documentId: id, editingDocumentId: undefined }); document.documentElement.scrollTop = 0; };
  const openDocumentEditor = (id?: string) => { go({ ...navigation, view: 'newDocument', documentId: undefined, editingDocumentId: id }); document.documentElement.scrollTop = 0; };
  const openConfigurationModule = (module: ConfigurationModule) => go({ ...navigation, view: 'settings', module, documentId: undefined, editingDocumentId: undefined });
  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const query = searchText.trim();
    if (!query) return;
    setSearchQuery(query); setSearchKey((key) => key + 1); openDocumentBox('all');
  }
  async function selectUnit(unitId: string) {
    setSwitchingUnitId(unitId);
    const switched = await onSwitchUnit(unitId);
    setSwitchingUnitId(null);
    if (!switched) return;
    setUnitMenuOpen(false); go({ view: 'home', box: 'inbox', module: navigation.module }, true); document.documentElement.scrollTop = 0;
  }
  useEffect(() => {
    // Voltar/avançar restauram a tela a partir do estado do histórico; o endereço continua fixo.
    function restore(event: PopStateEvent) { setNavigation(readNavigation(event.state)); setMenuOpen(false); }
    saveNavigation(readNavigation(), true); // registra o estado inicial uma única vez
    window.addEventListener('popstate', restore);
    return () => window.removeEventListener('popstate', restore);
  }, []);
  useEffect(() => {
    function closeUserMenu(event: PointerEvent) { if (!userMenuRef.current?.contains(event.target as Node)) setUserMenuOpen(false); }
    function closeWithEscape(event: KeyboardEvent) { if (event.key === 'Escape') { setUserMenuOpen(false); setUnitMenuOpen(false); setMenuOpen(false); } }
    document.addEventListener('pointerdown', closeUserMenu);
    document.addEventListener('keydown', closeWithEscape);
    return () => { document.removeEventListener('pointerdown', closeUserMenu); document.removeEventListener('keydown', closeWithEscape); };
  }, []);
  const boxLinks: Array<{ box: DocumentBox; label: string; icon: IconName; count: number | undefined; highlight: boolean }> = [
    { box: 'inbox', label: 'Recebidos', icon: 'inbox', count: dashboard?.unread, highlight: true },
    { box: 'sent', label: 'Enviados', icon: 'send', count: undefined, highlight: false },
    { box: 'drafts', label: 'Rascunhos', icon: 'draft', count: dashboard?.drafts, highlight: false },
    { box: 'signatures', label: 'Para assinar', icon: 'sign', count: dashboard?.awaitingSignature, highlight: true },
    { box: 'cancelled', label: 'Cancelados', icon: 'ban', count: undefined, highlight: false },
  ];
  return (
    <div className={`app-layout ${menuOpen ? 'nav-open' : ''} ${!compactViewport && sidebarHidden ? 'sidebar-hidden' : ''}`}>
      <aside className="sidebar" id="menu-lateral" aria-label="Menu lateral">
        <div className="sidebar-brand">{branding.crestUrl ? <img src={branding.crestUrl} alt="Brasão da Prefeitura" /> : <span className="brand-mark">PS</span>}<div><strong>Comunicação Interna</strong><small>{branding.legalName}</small></div>{compactViewport && <button type="button" className="sidebar-close" aria-label="Fechar menu" onClick={() => setMenuOpen(false)}>×</button>}</div>
        {canCreateDocuments && <button type="button" className="sidebar-new" onClick={() => openDocumentEditor()}><Icon name="plus" />Novo documento</button>}
        <nav className="sidebar-nav" aria-label="Navegação principal">
          <button type="button" className="sidebar-link" aria-current={view === 'home' ? 'page' : undefined} onClick={goHome}><Icon name="home" /><span>Início</span></button>
          {canReadDocuments && <><p className="sidebar-label">Documentos</p>{boxLinks.filter((item) => !readOnlyUnit || item.box === 'inbox' || item.box === 'sent' || item.box === 'cancelled').map((item) => <button type="button" className="sidebar-link" key={item.box} aria-current={view === 'documents' && documentBox === item.box ? 'page' : undefined} onClick={() => openDocumentBox(item.box)}><Icon name={item.icon} /><span>{item.label}</span>{item.count ? <b className={`sidebar-count ${item.highlight ? 'highlight' : ''}`} aria-label={`${item.count} pendente(s)`}>{item.count > 99 ? '99+' : item.count}</b> : null}</button>)}</>}
          {(canViewReports || canViewAudit || canManageOrganization) && <p className="sidebar-label">Gestão</p>}
          {canViewReports && <button type="button" className="sidebar-link" aria-current={view === 'reports' ? 'page' : undefined} onClick={() => navigate('reports')}><Icon name="chart" /><span>Relatórios</span></button>}
          {canViewAudit && <button type="button" className="sidebar-link" aria-current={view === 'audit' ? 'page' : undefined} onClick={() => navigate('audit')}><Icon name="shield" /><span>Auditoria</span></button>}
          {canManageOrganization && <><button type="button" className={`sidebar-group ${view === 'settings' ? 'active' : ''}`} aria-expanded={settingsExpanded} onClick={() => setSettingsExpanded((expanded) => !expanded)}><Icon name="gear" /><span>Configurações</span><ChevronIcon expanded={settingsExpanded} /></button>{settingsExpanded && <div className="sidebar-submenu" aria-label="Submódulos de configurações">{allowedSettingsModules.map(([module, label]) => <button type="button" key={module} aria-current={view === 'settings' && visibleConfigurationModule === module ? 'page' : undefined} onClick={() => openConfigurationModule(module)}>{label}</button>)}</div>}</>}
        </nav>
        <p className="sidebar-foot">Acesso institucional seguro</p>
      </aside>
      {menuOpen && <div className="sidebar-overlay" role="presentation" onClick={() => setMenuOpen(false)} />}
      <div className="app-main">
        <header className="topbar">
          <button className="menu-trigger" type="button" aria-label={sidebarVisible ? 'Fechar menu lateral' : 'Abrir menu lateral'} title={sidebarVisible ? 'Fechar menu lateral' : 'Abrir menu lateral'} aria-controls="menu-lateral" aria-expanded={sidebarVisible} onClick={() => setSidebarVisible(!sidebarVisible)}><Icon name={sidebarVisible ? 'sidebar' : 'menu'} /></button>
          {canReadDocuments && <form className="global-search" role="search" onSubmit={submitSearch}><Icon name="search" /><input type="search" aria-label="Buscar documentos" placeholder="Buscar por número, assunto ou conteúdo" maxLength={200} value={searchText} onChange={(event) => setSearchText(event.target.value)} /></form>}
          <div className="topbar-actions">
            <div className={`unit-selector ${unitMenuOpen ? 'open' : ''}`}><button className="unit-selector-trigger" type="button" aria-label="Setor atual" aria-haspopup="dialog" aria-expanded={unitMenuOpen} disabled={!currentUnit || switchingUnitId !== null} title={currentUnit ? `${currentUnit.name} — ${currentUnit.secretariatName}` : 'Sem setor autorizado'} onClick={() => { setUserMenuOpen(false); setUnitMenuOpen(true); }}><span className="unit-selector-text">{currentUnit ? <><strong>{currentUnit.name}</strong><small>{currentUnit.secretariatName}</small></> : <strong>Sem setor autorizado</strong>}</span>{readOnlyUnit && <b className="read-only-badge">Apenas leitura</b>}<ChevronIcon expanded={unitMenuOpen} /></button></div>
            {canReadDocuments && <NotificationCenter items={dashboard?.notifications ?? []} onOpenBox={openDocumentBox} />}
            <div className={`user-menu ${userMenuOpen ? 'open' : ''}`} ref={userMenuRef}>
              <button className="user-menu-trigger" type="button" aria-label="Abrir menu do usuário" aria-haspopup="menu" aria-expanded={userMenuOpen} title={session.user.name} onClick={() => setUserMenuOpen((open) => !open)}><span className="user-avatar" aria-hidden="true">{initials}</span><span className="user-menu-name">{displayedUserName}</span><ChevronIcon expanded={userMenuOpen} /></button>
              {userMenuOpen && <div className="user-menu-popover" role="menu"><button type="button" role="menuitem" onClick={() => { setUserMenuOpen(false); onLogout(); }}><LogoutIcon /><span>Sair</span></button></div>}
            </div>
          </div>
        </header>
        {unitMenuOpen && <UnitSelectionModal units={session.availableUnits} currentUnitId={session.currentUnitId} switchingUnitId={switchingUnitId} onSelect={(unitId) => void selectUnit(unitId)} onClose={() => setUnitMenuOpen(false)} />}
        <main className="app-content">
          {view === 'home' ? <DashboardHome userName={displayedUserName} currentUnitName={currentUnit?.name ?? 'não definido'} readOnly={readOnlyUnit} data={dashboard} failed={dashboardFailed} onOpenBox={openDocumentBox} onOpenDocument={openDocument} /> : view === 'documents' && canReadDocuments
            ? <Documents box={documentBox} quickFilter={documentQuickFilter} searchQuery={searchQuery} searchKey={searchKey} openDocumentId={openingDocumentId} onBoxChange={(box) => openDocumentBox(box)} onEditDraft={openDocumentEditor} canSign={session.permissions.includes('document.sign')} canRespond={session.permissions.includes('document.respond')} canCancel={session.permissions.includes('document.cancel')} readOnly={readOnlyUnit} branding={branding} />
            : view === 'newDocument' && canCreateDocuments
              ? <NewDocument documentId={editingDocumentId} onSaved={() => openDocumentBox('drafts')} />
            : view === 'reports' && canViewReports
              ? <Reports currentUnitId={session.currentUnitId} currentUnitName={currentUnit ? `${currentUnit.secretariatName} / ${currentUnit.name}` : 'Setor não definido'} institutionName={branding.legalName} onOpenDocuments={(filter) => openDocumentBox('inbox', filter)} />
            : view === 'audit' && canViewAudit
              ? <Audit currentUnitId={session.currentUnitId} />
          : canManageOrganization
            ? <OrganizationAdmin canManageUsers={session.permissions.includes('users.manage')} canManageMemberships={session.permissions.includes('memberships.manage')} canManagePermissions={session.permissions.includes('permissions.manage')} currentUnitId={session.currentUnitId} currentUserId={session.user.id} activeModule={visibleConfigurationModule} />
            : <section className="empty-state"><h2>Acesso não autorizado</h2></section>}
        </main>
      </div>
    </div>
  );
}

export function App() {
  const [session, setSession] = useState<SessionResponse | null | undefined>(undefined);
  const [branding, setBranding] = useState<Branding>(defaultBranding);
  const [validationCode] = useState(validationCodeFromAddress);
  const [unavailable, setUnavailable] = useState(false);

  // Sem resposta da API (fora do ar): mostra a tela de indisponibilidade em vez de cair no login.
  async function loadSession() {
    try {
      const current = await getSession();
      setUnavailable(false);
      setSession(current);
    } catch (error) {
      if (isServiceUnavailable(error)) setUnavailable(true);
      else setSession(null);
    }
  }

  useEffect(() => {
    if (validationCode) return;
    clearLegacyAddress();
    void loadSession();
    // O brasão muda raramente: a marca é consultada ao abrir e novamente só quando alterada nas configurações.
    let version = 0;
    const refreshBranding = () => {
      void getBranding().then((current) => setBranding({ ...current, crestUrl: current.crestUrl && current.crestUrl !== staticCrestUrl ? `${current.crestUrl}?v=${version}` : current.crestUrl }));
    };
    refreshBranding();
    const stopBranding = onChange('branding', () => { version = Date.now(); invalidate('/v1/institution/branding'); refreshBranding(); });
    const stopSession = onSessionExpired(() => { clearApiCache(); setSession(null); });
    const stopConsent = onConsentRequired(() => { void getSession().then(setSession).catch(() => setSession(null)); });
    const stopRefresh = onSessionRefresh(() => { void getSession().then(setSession).catch(() => setSession(null)); });
    return () => { stopBranding(); stopSession(); stopConsent(); stopRefresh(); };
  }, [validationCode]);

  async function logout() {
    try { await api('/v1/auth/logout', { method: 'POST' }); } catch { /* a sessão local é encerrada mesmo sem resposta */ }
    clearApiCache(); saveNavigation(initialNavigation, true); setSession(null);
  }

  async function switchUnit(unitId: string): Promise<boolean> {
    try {
      const result = await api<{ currentUnitId: string; permissions: string[] }>('/v1/auth/unit', { method: 'POST', body: { unitId } });
      clearApiCache();
      setSession((current) => current ? { ...current, currentUnitId: result.currentUnitId, permissions: result.permissions } : current);
      return true;
    } catch { return false; }
  }

  if (validationCode) return <SignatureValidator code={validationCode} />;
  if (unavailable) return <ServiceUnavailable onRetry={async () => { clearApiCache(); await loadSession(); invalidate('/v1/institution/branding'); void getBranding().then(setBranding); }} />;
  if (session === undefined) return <main className="loading-page" aria-label="Carregando">Carregando acesso seguro…</main>;
  if (session === null) return <Login branding={branding} onAuthenticated={setSession} />;
  if (session.user.passwordResetRequired) return <PasswordChange branding={branding} userName={session.user.name} onComplete={() => setSession((current) => current ? { ...current, user: { ...current.user, passwordResetRequired: false } } : current)} onLogout={() => void logout()} />;
  if (session.pendingConsentTerm) return <AuthLayout branding={branding} wide><ConsentAcceptance term={session.pendingConsentTerm} userName={session.user.name} onAccepted={() => { clearApiCache(); setSession((current) => current ? { ...current, pendingConsentTerm: null } : current); }} onOutdated={() => void getSession().then(setSession)} onLogout={() => void logout()} /></AuthLayout>;
  if (session.user.type === 'ADMIN' && !session.user.mfaEnabled) return <MfaEnrollment branding={branding} userName={session.user.name} onComplete={() => void getSession().then(setSession)} onLogout={() => void logout()} />;
  return <Dashboard session={session} branding={branding} onLogout={() => void logout()} onSwitchUnit={switchUnit} />;
}
