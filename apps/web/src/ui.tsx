import type { ReactNode } from 'react';

export type IconName = 'home' | 'inbox' | 'send' | 'draft' | 'sign' | 'chart' | 'shield' | 'gear' | 'plus' | 'search' | 'menu' | 'mail' | 'alert' | 'sidebar' | 'check' | 'clock' | 'lock' | 'users' | 'building' | 'ban';
const iconPaths: Record<IconName, ReactNode> = {
  ban: <><circle cx="12" cy="12" r="8" /><path d="m6.5 6.5 11 11" /></>,
  home: <><path d="m4 11 8-7 8 7" /><path d="M6.5 10v10h11V10M9.5 20v-6h5v6" /></>,
  inbox: <><path d="M4 13h4l1.5 3h5L16 13h4" /><path d="M5.5 5h13L20 13v6H4v-6z" /></>,
  send: <><path d="M21 3 10 14" /><path d="M21 3 14.5 21l-4.5-7-7-4.5z" /></>,
  draft: <><path d="M14 3H6v18h12V7z" /><path d="M14 3v4h4M9 13h6M9 17h4" /></>,
  sign: <><path d="M3 17c3-3 4-9 6-9s0 9 3 9 3-4 5-4 2 3 4 3" /><path d="M3 21h18" /></>,
  chart: <path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />,
  shield: <><path d="M12 3 5 6v5c0 4.5 3 8 7 10 4-2 7-5.5 7-10V6z" /><path d="m9 12 2 2 4-4" /></>,
  gear: <><circle cx="12" cy="12" r="3" /><path d="M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1" /></>,
  plus: <path d="M12 5v14M5 12h14" />,
  search: <><circle cx="11" cy="11" r="7" /><path d="m20 20-3.5-3.5" /></>,
  menu: <path d="M4 7h16M4 12h16M4 17h16" />,
  mail: <><rect x="3" y="5" width="18" height="14" rx="2" /><path d="m3 7 9 6 9-6" /></>,
  alert: <><circle cx="12" cy="12" r="9" /><path d="M12 7v6M12 16.5v.5" /></>,
  sidebar: <><rect x="3" y="4" width="18" height="16" rx="2" /><path d="M9 4v16M15 10l-2 2 2 2" /></>,
  check: <><circle cx="12" cy="12" r="9" /><path d="m8.5 12 2.5 2.5 4.5-5" /></>,
  clock: <><circle cx="12" cy="12" r="9" /><path d="M12 7v5l3 2" /></>,
  lock: <><rect x="5" y="11" width="14" height="10" rx="2" /><path d="M8 11V8a4 4 0 0 1 8 0v3" /></>,
  users: <><circle cx="9" cy="8" r="3.25" /><path d="M3.5 19c.5-3 2.6-4.75 5.5-4.75S14 16 14.5 19M15.5 5a3.25 3.25 0 0 1 0 6.25M17 14.5c2 .5 3.2 2 3.5 4.5" /></>,
  building: <><path d="M4 21V5l8-2v18M12 8h8v13M2 21h20" /><path d="M7.5 8h1M7.5 12h1M7.5 16h1M15.5 12h1M15.5 16h1" /></>,
};
export function Icon({ name }: { name: IconName }) { return <svg className="ui-icon" aria-hidden="true" viewBox="0 0 24 24">{iconPaths[name]}</svg>; }

// Cabeçalho padrão das páginas internas (mesmo desenho do Início): trilha, título, descrição e ações.
export function PageHeader({ section, title, description, actions, id }: { section: string; title: string; description?: ReactNode; actions?: ReactNode; id?: string }) {
  return <header className="page-head" id={id}>
    <div>
      <nav className="page-trail" aria-label="Caminho da página"><span>{section}</span><b aria-hidden="true">›</b><span aria-current="page">{title}</span></nav>
      <h1>{title}</h1>
      {description && <p className="page-sub">{description}</p>}
    </div>
    {actions && <div className="page-actions">{actions}</div>}
  </header>;
}

export type KpiTone = 'info' | 'danger' | 'neutral' | 'success' | 'warning' | 'sign';
// Indicador numérico estático (Relatórios e Auditoria); no Início os cards são botões.
export function KpiCard({ label, value, tone, icon, hint }: { label: string; value: ReactNode; tone: KpiTone; icon: IconName; hint?: string }) {
  return <article className={`kpi-card ${tone}`}><span className="kpi-icon"><Icon name={icon} /></span><strong>{value}</strong><span className="kpi-label">{label}</span>{hint && <small className="kpi-hint">{hint}</small>}</article>;
}
