import { type FormEvent, type ReactNode, useEffect, useState } from 'react';
import { KpiCard, PageHeader } from './ui';
import { api, apiBase, errorText, isAbort } from './api';
import { SearchSelect } from './SearchSelect';

type Situation = 'all' | 'active' | 'inactive';
type UnitOption = { id: string; name: string; acronym: string | null; secretariatName: string; active: boolean };
type UnitUser = { userId: string; name: string; login: string | null; jobTitle: string | null; accountType: 'USER' | 'ADMIN'; accountActive: boolean; accountStatus: string; mfaEnabled: boolean; membershipActive: boolean; isDefault: boolean; linkedAt: string | null; statusChangedAt: string | null; statusChangedBy: string | null; lastLoginAt: string | null; permissions: string[]; situation: 'ACTIVE' | 'INACTIVE'; inactiveReason: string | null };
type Report = { unit: UnitOption; situation: Situation; generatedAt: string; totals: { total: number; active: number; inactive: number }; items: UnitUser[] };

const situationLabels: Record<Situation, string> = { all: 'Ativos e inativos', active: 'Somente ativos', inactive: 'Somente inativos' };
const formatDate = (value: string | null) => value ? new Date(value).toLocaleString('pt-BR') : '—';
const unitLabel = (unit: UnitOption) => `${unit.secretariatName} / ${unit.name}${unit.active ? '' : ' (setor inativo)'}`;

/** Relatório de auditoria com todos os usuários ativos e/ou inativos de um setor, exportável em CSV. */
export function UnitUsersReport({ tabs, currentUnitId }: { tabs: ReactNode; currentUnitId: string | null }) {
  const [units, setUnits] = useState<UnitOption[]>([]);
  const [unitId, setUnitId] = useState('');
  const [situation, setSituation] = useState<Situation>('all');
  const [applied, setApplied] = useState<{ unitId: string; situation: Situation } | null>(null);
  const [report, setReport] = useState<Report | null>(null);
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    void api<UnitOption[]>('/v1/audit-reports/unit-users/units', { signal: controller.signal, cacheMs: 60_000 }).then((list) => {
      setUnits(list);
      const initial = list.find((unit) => unit.id === currentUnitId) ?? list[0];
      if (initial) { setUnitId(initial.id); setApplied({ unitId: initial.id, situation: 'all' }); }
    }).catch((error: unknown) => { if (!isAbort(error)) setMessage(errorText(error, 'Não foi possível carregar os setores.')); });
    return () => controller.abort();
  }, [currentUnitId]);

  useEffect(() => {
    if (!applied) return undefined;
    const controller = new AbortController();
    setLoading(true); setMessage('');
    void api<Report>(`/v1/audit-reports/unit-users?${new URLSearchParams(applied)}`, { signal: controller.signal })
      .then(setReport)
      .catch((error: unknown) => { if (!isAbort(error)) setMessage(errorText(error, 'Não foi possível emitir o relatório.')); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [applied]);

  function emit(event: FormEvent) { event.preventDefault(); if (unitId) setApplied({ unitId, situation }); }
  const exportUrl = applied ? `${apiBase}/v1/audit-reports/unit-users.csv?${new URLSearchParams(applied)}` : undefined;

  return <section className="audit-workspace">
    <PageHeader section="Gestão" title="Auditoria" description="Relatório dos usuários ativos e inativos de qualquer setor, com a situação da conta, do vínculo e as permissões no setor. O CPF nunca é exibido." actions={exportUrl ? <a className="page-action secondary" href={exportUrl}>Exportar CSV</a> : undefined} />
    {tabs}
    {message && <p className="form-error" role="alert">{message}</p>}
    <section className="panel records-panel tabular-records">
      <form className="document-filters unit-users-filters" onSubmit={emit}>
        <label>Secretaria / setor<SearchSelect value={unitId} onChange={setUnitId} required disabled={units.length === 0} placeholder={units.length === 0 ? 'Carregando setores…' : 'Digite para buscar o setor'} options={units.map((unit) => ({ value: unit.id, label: unitLabel(unit) }))} /></label>
        <label>Situação<select value={situation} onChange={(event) => setSituation(event.target.value as Situation)}>{(Object.keys(situationLabels) as Situation[]).map((value) => <option key={value} value={value}>{situationLabels[value]}</option>)}</select></label>
        <div className="document-filter-actions"><button type="submit" disabled={!unitId || loading}>{loading ? 'Emitindo…' : 'Emitir relatório'}</button></div>
      </form>
      {report && <>
        <section className="kpi-grid audit-kpis" aria-label="Totais do setor"><KpiCard label="Usuários do setor" value={report.totals.total} tone="neutral" icon="users" hint="Com vínculo ativo ou inativo" /><KpiCard label="Ativos" value={report.totals.active} tone="success" icon="check" hint="Conta e vínculo ativos" /><KpiCard label="Inativos" value={report.totals.inactive} tone={report.totals.inactive > 0 ? 'warning' : 'neutral'} icon="lock" hint="Conta ou vínculo inativo" /></section>
        <div className="document-results-summary"><strong>{report.items.length}</strong> usuário(s) — {unitLabel(report.unit)} · {situationLabels[report.situation]} · emitido em {formatDate(report.generatedAt)}</div>
        <div className="data-table-wrap"><table className="data-table unit-users-table"><thead><tr><th>Usuário</th><th>Situação no setor</th><th>Conta</th><th>Vínculo</th><th>Último acesso</th><th>Permissões no setor</th></tr></thead><tbody>
          {report.items.length === 0 ? <tr><td colSpan={6} className="table-empty">Nenhum usuário encontrado para esta situação.</td></tr> : report.items.map((user) => <tr key={user.userId}>
            <td><strong>{user.name}</strong><small>{user.login ?? 'Sem login'} · {user.jobTitle ?? 'Cargo não informado'}</small></td>
            <td><span className={`status-badge ${user.situation === 'ACTIVE' ? 'active' : 'inactive'}`}>{user.situation === 'ACTIVE' ? 'Ativo' : 'Inativo'}</span>{user.inactiveReason && <small>{user.inactiveReason}</small>}</td>
            <td>{user.accountType === 'ADMIN' ? 'Administrador' : 'Usuário'}<small>Duas etapas: {user.mfaEnabled ? 'ativa' : 'não ativa'}</small></td>
            <td>{user.membershipActive ? 'Ativo' : 'Inativo'}{user.isDefault ? ' · padrão' : ''}<small>Vinculado em {formatDate(user.linkedAt)}</small><small>Alterado em {formatDate(user.statusChangedAt)}{user.statusChangedBy ? ` por ${user.statusChangedBy}` : ''}</small></td>
            <td>{formatDate(user.lastLoginAt)}</td>
            <td>{user.permissions.length === 0 ? '—' : <span className="unit-users-permissions">{user.permissions.map((permission) => <code key={permission}>{permission}</code>)}</span>}</td>
          </tr>)}
        </tbody></table></div>
      </>}
    </section>
  </section>;
}
