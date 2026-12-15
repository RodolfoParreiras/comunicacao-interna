import { type FormEvent, useEffect, useState } from 'react';
import type { DocumentQuickFilter } from './DocumentWorkspace';
import { Icon, KpiCard, PageHeader, type IconName, type KpiTone } from './ui';
import { api, apiBase, errorText, isAbort } from './api';
type Report = {
  period: { from: string; to: string };
  totals: { received: number; sent: number; acknowledged: number; pendingAcknowledgement: number; overdue: number; averageAcknowledgementHours: number | null };
  byType: Array<{ documentTypeId: string; typeName: string; received: number; sent: number }>;
  pending: Array<{ id: string; documentNumber: string | null; subject: string; typeName: string; originUnitName: string; sentAt: string | null; deadline: string | null; overdue: boolean }>;
};

function inputDate(date: Date) { const offset = date.getTimezoneOffset() * 60_000; return new Date(date.getTime() - offset).toISOString().slice(0, 10); }

export function Reports({ currentUnitId, currentUnitName, institutionName, onOpenDocuments }: { currentUnitId: string | null; currentUnitName: string; institutionName: string; onOpenDocuments: (filter: DocumentQuickFilter) => void }) {
  const today = inputDate(new Date()); const initialFrom = inputDate(new Date(Date.now() - 29 * 24 * 60 * 60 * 1000));
  const [dateFrom, setDateFrom] = useState(initialFrom); const [dateTo, setDateTo] = useState(today); const [appliedPeriod, setAppliedPeriod] = useState({ dateFrom: initialFrom, dateTo: today });
  const [report, setReport] = useState<Report | null>(null); const [message, setMessage] = useState(''); const [loading, setLoading] = useState(false);
  useEffect(() => {
    if (!currentUnitId) return;
    const controller = new AbortController(); setLoading(true); setMessage('');
    const params = new URLSearchParams(appliedPeriod);
    void api<Report>(`/v1/reports/unit?${params}`, { signal: controller.signal }).then(setReport).catch((error: unknown) => { if (!isAbort(error)) setMessage(errorText(error, 'Não foi possível gerar o relatório.')); }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [appliedPeriod, currentUnitId]);
  function submit(event: FormEvent) { event.preventDefault(); if (dateFrom > dateTo) { setMessage('A data inicial não pode ser posterior à data final.'); return; } setAppliedPeriod({ dateFrom, dateTo }); }
  const average = report?.totals.averageAcknowledgementHours;
  const metrics: Array<[string, number | string | undefined, KpiTone, IconName]> = [
    ['Recebidos', report?.totals.received, 'info', 'inbox'], ['Enviados', report?.totals.sent, 'neutral', 'send'], ['Ciências registradas', report?.totals.acknowledged, 'success', 'check'],
    ['Ciências pendentes', report?.totals.pendingAcknowledgement, 'warning', 'clock'], ['Prazos vencidos', report?.totals.overdue, 'danger', 'alert'], ['Tempo médio de ciência', average === null || average === undefined ? (report ? '—' : undefined) : `${average.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} h`, 'sign', 'clock'],
  ];
  const exportUrl = `${apiBase}/v1/reports/unit.csv?${new URLSearchParams(appliedPeriod)}`;
  const formatDay = (value: string) => new Date(`${value}T12:00:00`).toLocaleDateString('pt-BR');
  return <section className="report-workspace">
    <PageHeader section="Gestão" title="Relatórios" description={<>Relatório operacional do setor <strong>{currentUnitName}</strong>, restrito ao período selecionado.</>} actions={<><a className="page-action secondary" href={exportUrl}>Exportar CSV</a><button type="button" className="page-action secondary" disabled={!report || loading} onClick={() => window.print()}>Imprimir</button></>} />
    <div className="report-print-header"><strong>{institutionName}</strong><span>Relatório operacional</span><small>{currentUnitName} · período de {formatDay(appliedPeriod.dateFrom)} a {formatDay(appliedPeriod.dateTo)}</small></div>
    <form className="panel toolbar-panel report-filters" onSubmit={submit}><label>Data inicial<input type="date" value={dateFrom} max={dateTo} onChange={(event) => setDateFrom(event.target.value)} required /></label><label>Data final<input type="date" value={dateTo} min={dateFrom} max={today} onChange={(event) => setDateTo(event.target.value)} required /></label><button type="submit" className="page-action" disabled={loading}>{loading ? 'Gerando…' : 'Gerar relatório'}</button><p className="toolbar-note">Período aplicado: {formatDay(appliedPeriod.dateFrom)} a {formatDay(appliedPeriod.dateTo)}</p></form>
    {message && <p className="form-error" role="alert">{message}</p>}
    <section className="kpi-grid report-kpis" aria-label="Indicadores do relatório">{metrics.map(([label, value, tone, icon]) => <KpiCard key={label} label={label} value={value ?? '—'} tone={tone} icon={icon} />)}</section>
    <div className="home-grid report-grid">
      <section className="panel" aria-labelledby="relatorio-tipos"><header className="panel-head"><div><h2 id="relatorio-tipos">Movimentação por tipo documental</h2><p className="panel-sub">Comparativo de documentos recebidos e enviados</p></div></header><div className="data-table-wrap"><table className="data-table"><thead><tr><th>Tipo documental</th><th>Recebidos</th><th>Enviados</th><th>Total</th></tr></thead><tbody>{report?.byType.length ? report.byType.map((item) => <tr key={item.documentTypeId}><td><strong>{item.typeName}</strong></td><td>{item.received}</td><td>{item.sent}</td><td><strong>{item.received + item.sent}</strong></td></tr>) : <tr><td className="table-empty" colSpan={4}>Nenhuma movimentação no período.</td></tr>}</tbody></table></div></section>
      <section className="panel report-pending-panel" aria-labelledby="relatorio-pendencias"><header className="panel-head"><div><h2 id="relatorio-pendencias">Pendências de ciência</h2><p className="panel-sub">Até 10 documentos que exigem sua atenção</p></div><button type="button" className="link-button" onClick={() => onOpenDocuments('awaitingAcknowledgement')}>Ver todos</button></header>{report?.pending.length ? <ul className="deadline-list">{report.pending.map((item) => <li key={item.id}><div className="deadline-row"><span className={`deadline-date ${item.overdue ? 'overdue' : ''}`}>{item.deadline ? <><b>{new Date(item.deadline).toLocaleDateString('pt-BR', { day: '2-digit' })}</b><small>{new Date(item.deadline).toLocaleDateString('pt-BR', { month: 'short' }).replace('.', '')}</small></> : <Icon name="clock" />}</span><span><strong>{item.subject}</strong><small>{item.typeName} {item.documentNumber ?? ''} · {item.originUnitName}{item.deadline ? '' : ' · sem prazo'}</small></span>{item.overdue && <span className="status-chip danger">Vencido</span>}</div></li>)}</ul> : <p className="panel-empty">Nenhuma pendência no período.</p>}</section>
    </div>
  </section>;
}
