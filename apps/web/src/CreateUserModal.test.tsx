import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { OrganizationAdmin } from './OrganizationAdmin';

const estrutura = { secretariats: [], units: [], users: [{ id: 'admin', name: 'Gestora Atual', login: 'gestora.atual', email: null, registration: null, jobTitle: 'Gestora', active: true, type: 'ADMIN', status: 'ACTIVE' }], memberships: [], permissions: [], permissionGrants: [], institution: null, retentionPolicy: null };

describe('Cadastro de usuário em modal', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('esconde o formulário e o abre em modal pelo botão de cadastro', async () => {
    let falhar = true;
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => {
      if ((init?.method ?? 'GET') === 'GET') return new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (falhar) { falhar = false; return new Response(JSON.stringify({ error: 'Login já cadastrado.' }), { status: 409, headers: { 'Content-Type': 'application/json' } }); }
      return new Response(JSON.stringify({ id: 'novo', name: 'Maria da Silva' }), { status: 201, headers: { 'Content-Type': 'application/json' } });
    });
    render(<OrganizationAdmin canManageUsers canManageMemberships={false} canManagePermissions={false} currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    await screen.findByText('Gestora Atual');
    expect(screen.queryByLabelText(/^cpf$/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar novo usuário' }));
    const modal = screen.getByRole('dialog', { name: 'Novo usuário' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    fireEvent.change(within(modal).getByLabelText(/^nome$/i), { target: { value: 'Maria da Silva' } });
    expect(within(modal).getByLabelText(/^login$/i)).toHaveValue('maria.silva');
    fireEvent.change(within(modal).getByLabelText(/^cpf$/i), { target: { value: '52998224725' } });
    fireEvent.change(within(modal).getByLabelText(/^cargo$/i), { target: { value: 'Analista' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar usuário' }));
    expect(await within(modal).findByRole('alert')).toHaveTextContent('Login já cadastrado.');

    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar usuário' }));
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Novo usuário' })).not.toBeInTheDocument());
    const envio = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST').at(-1);
    expect(JSON.parse(String(envio?.[1]?.body))).toMatchObject({ name: 'Maria da Silva', login: 'maria.silva', cpf: '529.982.247-25', jobTitle: 'Analista', active: true, type: 'USER' });
  });

  it('não mostra o botão de cadastro para quem não gerencia usuários', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    render(<OrganizationAdmin canManageUsers={false} canManageMemberships canManagePermissions={false} currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    await screen.findByText('Gestora Atual');
    expect(screen.queryByRole('button', { name: 'Cadastrar novo usuário' })).not.toBeInTheDocument();
  });
});
