import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { clearApiCache } from './api';
import { Audit } from './Audit';
import { chooseOption } from './test/searchSelect';

const setores = [
  { id: 'unit-1', name: 'Gabinete', acronym: 'GAB', secretariatName: 'Administração', active: true },
  { id: 'unit-2', name: 'Protocolo', acronym: 'PRO', secretariatName: 'Administração', active: false },
];
const usuario = { login: 'ana.lima', jobTitle: 'Analista', accountType: 'USER', accountActive: true, accountStatus: 'ACTIVE', mfaEnabled: false, isDefault: true, linkedAt: '2026-01-10T12:00:00.000Z', statusChangedAt: '2026-01-10T12:00:00.000Z', statusChangedBy: 'Gestora', lastLoginAt: null, permissions: ['document.read'] };

function relatorio(unitId: string, situation: string) {
  const unit = setores.find((item) => item.id === unitId);
  const items = [
    { ...usuario, userId: 'u1', name: 'Ana Lima', membershipActive: true, situation: 'ACTIVE', inactiveReason: null },
    { ...usuario, userId: 'u2', name: 'Bruno Reis', membershipActive: false, situation: 'INACTIVE', inactiveReason: 'Vínculo inativo' },
  ].filter((item) => situation === 'all' || item.situation === situation.toUpperCase());
  return { unit, situation, generatedAt: '2026-12-15T12:00:00.000Z', totals: { total: 2, active: 1, inactive: 1 }, items };
}

describe('Relatório de usuários do setor', () => {
  afterEach(() => { cleanup(); clearApiCache(); vi.restoreAllMocks(); });

  it('emite o relatório do setor escolhido com filtro de situação e exportação CSV', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = new URL(String(input), 'http://localhost');
      if (url.pathname.endsWith('/audit-reports/unit-users/units')) return new Response(JSON.stringify(setores), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.pathname.endsWith('/audit-reports/unit-users')) return new Response(JSON.stringify(relatorio(url.searchParams.get('unitId') ?? '', url.searchParams.get('situation') ?? 'all')), { status: 200, headers: { 'Content-Type': 'application/json' } });
      return new Response(JSON.stringify({ items: [], total: 0, page: 1, pageSize: 20 }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    });
    render(<Audit currentUnitId="unit-1" />);
    fireEvent.click(screen.getByRole('tab', { name: 'Usuários do setor' }));
    expect(await screen.findByText('Ana Lima')).toBeInTheDocument();
    expect(screen.getByText('Bruno Reis')).toBeInTheDocument();
    expect(screen.getByText('Vínculo inativo')).toBeInTheDocument();

    chooseOption(screen.getByRole('combobox', { name: /secretaria \/ setor/i }), 'Protocolo', 'protocolo');
    fireEvent.change(screen.getByRole('combobox', { name: /situação/i }), { target: { value: 'inactive' } });
    fireEvent.click(screen.getByRole('button', { name: 'Emitir relatório' }));
    await waitFor(() => expect(screen.queryByText('Ana Lima')).not.toBeInTheDocument());
    expect(screen.getByText('Bruno Reis')).toBeInTheDocument();
    expect(screen.getByText(/Protocolo \(setor inativo\) · Somente inativos/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Exportar CSV' }))
      .toHaveAttribute('href', '/api/v1/audit-reports/unit-users.csv?unitId=unit-2&situation=inactive');
    expect(fetchMock.mock.calls.some(([input]) => String(input).includes('unitId=unit-2&situation=inactive'))).toBe(true);
  });
});
