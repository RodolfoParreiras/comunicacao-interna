import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { OrganizationAdmin } from './OrganizationAdmin';
import { chooseOption } from './test/searchSelect';

const estrutura = {
  secretariats: [{ id: 'sec-1', name: 'Administração', active: true }],
  units: [
    { id: 'unit-1', secretariatId: 'sec-1', name: 'Gabinete', acronym: 'GAB', active: true },
    { id: 'unit-2', secretariatId: 'sec-1', name: 'Protocolo', acronym: 'PRO', active: true },
    { id: 'unit-3', secretariatId: 'sec-1', name: 'Tesouraria', acronym: 'TES', active: true },
  ],
  users: [
    { id: 'admin', name: 'Gestora Atual', login: 'gestora.atual', email: null, registration: null, jobTitle: 'Gestora', active: true, type: 'ADMIN', status: 'ACTIVE' },
    { id: 'user-2', name: 'Maria da Silva', login: 'maria.silva', email: null, registration: null, jobTitle: 'Analista', active: true, type: 'USER', status: 'ACTIVE' },
  ],
  memberships: [
    { userId: 'admin', unitId: 'unit-1', isDefault: true, active: true },
    { userId: 'user-2', unitId: 'unit-1', isDefault: true, active: true },
    { userId: 'user-2', unitId: 'unit-2', isDefault: false, active: false },
  ],
  permissions: [],
  permissionGrants: [],
  institution: null,
  retentionPolicy: null,
};

function simularApi() {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => (init?.method ?? 'GET') === 'GET'
    ? new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } })
    : new Response(null, { status: init?.method === 'POST' ? 201 : 204 }));
}

function corpoEnviado(chamada: unknown[] | undefined) {
  const init = chamada?.[1] as RequestInit | undefined;
  return { method: init?.method, body: JSON.parse(String(init?.body)) as unknown };
}

describe('Vínculos na tabela de usuários', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('abre o modal com os vínculos do usuário e permite reativar e vincular a outro setor', async () => {
    const fetchMock = simularApi();
    render(<OrganizationAdmin canManageUsers={false} canManageMemberships canManagePermissions={false} currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    const linha = (await screen.findByText('Maria da Silva')).closest('tr');
    if (!linha) throw new Error('linha não encontrada');
    fireEvent.click(within(linha).getByRole('button', { name: 'Vínculos' }));
    const modal = screen.getByRole('dialog', { name: 'Maria da Silva' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    const lista = within(modal).getByRole('list', { name: 'Setores vinculados' });
    expect(within(lista).getAllByRole('listitem')).toHaveLength(2);
    expect(within(lista).getByText('Setor padrão')).toBeInTheDocument();

    fireEvent.click(within(modal).getByRole('button', { name: 'Reativar' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(true));
    expect(corpoEnviado(fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT'))).toEqual({ method: 'PUT', body: { userId: 'user-2', unitId: 'unit-2', isDefault: false, active: true } });

    const seletor = within(modal).getByRole('combobox', { name: /secretaria \/ setor/i });
    fireEvent.focus(seletor);
    expect(within(screen.getByRole('listbox')).getAllByRole('option').map((opcao) => opcao.textContent)).toEqual(['Administração / Tesouraria']);
    chooseOption(seletor, 'Tesouraria', 'tesou');
    fireEvent.click(within(modal).getByRole('button', { name: 'Vincular' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true));
    expect(corpoEnviado(fetchMock.mock.calls.find(([, init]) => init?.method === 'POST'))).toEqual({ method: 'POST', body: { userId: 'user-2', unitId: 'unit-3', isDefault: false } });
  });

  it('impede inativar o próprio acesso atual e só mostra o botão a quem gerencia vínculos', async () => {
    simularApi();
    const { unmount } = render(<OrganizationAdmin canManageUsers canManageMemberships={false} canManagePermissions={false} currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    await screen.findByText('Maria da Silva');
    expect(screen.queryByRole('button', { name: 'Vínculos' })).not.toBeInTheDocument();
    unmount();

    render(<OrganizationAdmin canManageUsers={false} canManageMemberships canManagePermissions={false} currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    const linhaPropria = (await screen.findByText('Gestora Atual')).closest('tr');
    if (!linhaPropria) throw new Error('linha não encontrada');
    fireEvent.click(within(linhaPropria).getByRole('button', { name: 'Vínculos' }));
    const modal = screen.getByRole('dialog', { name: 'Gestora Atual' });
    expect(within(modal).getByRole('button', { name: 'Inativar' })).toBeDisabled();
    expect(within(modal).getByText('Seu acesso atual')).toBeInTheDocument();
  });
});
