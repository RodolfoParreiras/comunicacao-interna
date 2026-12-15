import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { OrganizationAdmin } from './OrganizationAdmin';
import { chooseOption } from './test/searchSelect';

const estrutura = {
  secretariats: [{ id: 'sec-1', name: 'Administração', active: true }],
  units: [{ id: 'unit-1', secretariatId: 'sec-1', name: 'Gabinete', acronym: 'GAB', active: true }],
  users: [{ id: 'admin', name: 'Gestora Atual', login: 'gestora.atual', email: null, registration: null, jobTitle: 'Gestora', active: true, type: 'ADMIN', status: 'ACTIVE' }],
  memberships: [], permissions: [], permissionGrants: [], institution: null, retentionPolicy: null,
};

function simularApi() {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => (init?.method ?? 'GET') === 'GET'
    ? new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } })
    : new Response(JSON.stringify({ id: 'novo', name: 'Novo' }), { status: 201, headers: { 'Content-Type': 'application/json' } }));
}

const props = { canManageUsers: true, canManageMemberships: false, canManagePermissions: false, currentUnitId: 'unit-1', currentUserId: 'admin' };

describe('Cadastro de secretarias e setores em modal', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('cadastra secretaria pelo modal aberto no botão', async () => {
    const fetchMock = simularApi();
    render(<OrganizationAdmin {...props} activeModule="secretariats" />);
    await screen.findByText('Administração');
    expect(screen.queryByRole('textbox', { name: /^nome$/i })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar nova secretaria' }));
    const modal = screen.getByRole('dialog', { name: 'Nova secretaria' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    expect(within(modal).queryByLabelText(/secretário/i)).not.toBeInTheDocument();
    fireEvent.change(within(modal).getByLabelText(/^nome$/i), { target: { value: 'Secretaria de Obras' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar secretaria' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const envio = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(String(envio?.[0])).toContain('/v1/organization/secretariats');
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ name: 'Secretaria de Obras' });
  });

  it('cadastra endereço e telefone da secretaria para o rodapé dos documentos', async () => {
    const fetchMock = simularApi();
    render(<OrganizationAdmin {...props} activeModule="secretariats" />);
    await screen.findByText('Administração');
    expect(screen.getByText('Da prefeitura')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar nova secretaria' }));
    const modal = screen.getByRole('dialog', { name: 'Nova secretaria' });
    expect(within(modal).getByText(/usa o endereço da prefeitura/i)).toBeInTheDocument();
    fireEvent.change(within(modal).getByLabelText(/^nome$/i), { target: { value: 'Secretaria de Saúde' } });
    fireEvent.change(within(modal).getByLabelText(/^logradouro$/i), { target: { value: 'Rua Direita' } });
    fireEvent.change(within(modal).getByLabelText(/^número$/i), { target: { value: '100' } });
    fireEvent.change(within(modal).getByLabelText(/^bairro$/i), { target: { value: 'Centro' } });
    fireEvent.change(within(modal).getByLabelText(/^cep$/i), { target: { value: '25850000' } });
    fireEvent.change(within(modal).getByLabelText(/^telefone$/i), { target: { value: '2422630000' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar secretaria' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const envio = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ name: 'Secretaria de Saúde', street: 'Rua Direita', number: '100', district: 'Centro', postalCode: '25850-000', phone: '(24) 2263-0000' });
  });

  it('cadastra setor pelo modal e mostra o erro dentro dele', async () => {
    let falhar = true;
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => {
      if ((init?.method ?? 'GET') === 'GET') return new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (falhar) { falhar = false; return new Response(JSON.stringify({ error: 'Setor já cadastrado nesta secretaria.' }), { status: 409, headers: { 'Content-Type': 'application/json' } }); }
      return new Response(JSON.stringify({ id: 'novo', name: 'Protocolo' }), { status: 201, headers: { 'Content-Type': 'application/json' } });
    });
    render(<OrganizationAdmin {...props} activeModule="units" />);
    await screen.findByText('Gabinete');
    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar novo setor' }));
    const modal = screen.getByRole('dialog', { name: 'Novo setor' });
    expect(within(modal).queryByLabelText(/chefe|responsável/i)).not.toBeInTheDocument();
    chooseOption(within(modal).getByLabelText(/^secretaria$/i), 'Administração', 'admin');
    fireEvent.change(within(modal).getByLabelText(/^nome$/i), { target: { value: 'Protocolo' } });
    fireEvent.change(within(modal).getByLabelText(/^sigla$/i), { target: { value: 'PRO' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar setor' }));
    expect(await within(modal).findByRole('alert')).toHaveTextContent('Setor já cadastrado nesta secretaria.');
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar setor' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const envio = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST').at(-1);
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ secretariatId: 'sec-1', name: 'Protocolo', acronym: 'PRO' });
  });
});
