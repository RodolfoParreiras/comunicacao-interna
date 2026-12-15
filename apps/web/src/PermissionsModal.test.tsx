import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { OrganizationAdmin } from './OrganizationAdmin';
import { chooseOption } from './test/searchSelect';

const estrutura = {
  secretariats: [{ id: 'sec-1', name: 'Administração', active: true }],
  units: [{ id: 'unit-1', secretariatId: 'sec-1', name: 'Gabinete', acronym: 'GAB', active: true }, { id: 'unit-2', secretariatId: 'sec-1', name: 'Protocolo', acronym: 'PRO', active: true }],
  users: [
    { id: 'admin', name: 'Gestora Atual', login: 'gestora.atual', email: null, registration: null, jobTitle: 'Gestora', active: true, type: 'ADMIN', status: 'ACTIVE' },
    { id: 'user-2', name: 'Maria da Silva', login: 'maria.silva', email: null, registration: null, jobTitle: 'Analista', active: true, type: 'USER', status: 'ACTIVE' },
    { id: 'user-3', name: 'João Sem Vínculo', login: 'joao.vinculo', email: null, registration: null, jobTitle: 'Analista', active: true, type: 'USER', status: 'ACTIVE' },
  ],
  memberships: [{ userId: 'admin', unitId: 'unit-1', isDefault: true, active: true }, { userId: 'user-2', unitId: 'unit-1', isDefault: true, active: true }, { userId: 'user-2', unitId: 'unit-2', isDefault: false, active: true }],
  permissions: [
    { id: 'p1', code: 'document.read', category: 'Documentos', name: 'Consultar documentos', description: 'Consultar.', basic: true, administrative: false },
    { id: 'p2', code: 'reports.unit', category: 'Gestão', name: 'Relatórios', description: 'Relatórios.', basic: false, administrative: false },
    { id: 'p3', code: 'users.manage', category: 'Configurações', name: 'Usuários', description: 'Usuários.', basic: false, administrative: true },
    { id: 'p4', code: 'permissions.manage', category: 'Configurações', name: 'Permissões', description: 'Permissões.', basic: false, administrative: true },
  ],
  permissionGrants: [{ userId: 'admin', unitId: 'unit-1', permissionCode: 'permissions.manage' }, { userId: 'admin', unitId: 'unit-1', permissionCode: 'users.manage' }, { userId: 'user-2', unitId: 'unit-1', permissionCode: 'document.read' }, { userId: 'user-2', unitId: 'unit-2', permissionCode: 'reports.unit' }],
  institution: null,
  retentionPolicy: null,
};

describe('Permissões na tabela de usuários', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('abre o modal de permissões pelo botão da linha do usuário', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    render(<OrganizationAdmin canManageUsers canManageMemberships={false} canManagePermissions currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    const linhaMaria = (await screen.findByText('Maria da Silva')).closest('tr');
    if (!linhaMaria) throw new Error('linha não encontrada');
    expect(within(linhaMaria).getByRole('button', { name: 'Editar' })).toBeInTheDocument();
    expect(within(linhaMaria).getByRole('button', { name: 'Redefinir senha' })).toBeInTheDocument();
    fireEvent.click(within(linhaMaria).getByRole('button', { name: 'Permissões' }));
    const modal = screen.getByRole('dialog', { name: 'Maria da Silva' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    expect(within(modal).getByRole('checkbox', { name: /consultar documentos/i })).toBeChecked();
    expect(within(modal).getByRole('checkbox', { name: /relatórios/i })).not.toBeChecked();
    expect(within(modal).getByRole('checkbox', { name: /usuários/i })).toBeDisabled();
    chooseOption(within(modal).getByRole('combobox', { name: /secretaria \/ setor/i }), 'Protocolo', 'proto');
    expect(within(modal).getByRole('checkbox', { name: /consultar documentos/i })).not.toBeChecked();
    expect(within(modal).getByRole('checkbox', { name: /relatórios/i })).toBeChecked();
    fireEvent.click(within(modal).getByRole('button', { name: 'Concluir' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('permite ao administrador ajustar todas as próprias permissões e orienta quando o usuário não tem vínculo', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify(estrutura), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    render(<OrganizationAdmin canManageUsers={false} canManageMemberships={false} canManagePermissions currentUnitId="unit-1" currentUserId="admin" activeModule="users" />);
    const linhaPropria = (await screen.findByText('Gestora Atual')).closest('tr');
    const linhaSemVinculo = screen.getByText('João Sem Vínculo').closest('tr');
    if (!linhaPropria || !linhaSemVinculo) throw new Error('linha não encontrada');
    fireEvent.click(within(linhaPropria).getByRole('button', { name: 'Permissões' }));
    const proprio = screen.getByRole('dialog', { name: 'Gestora Atual' });
    expect(within(proprio).getByText(/estas são as suas próprias permissões/i)).toBeInTheDocument();
    expect(within(proprio).getByRole('checkbox', { name: /^permissões/i })).toBeEnabled();
    expect(within(proprio).getByRole('checkbox', { name: /^usuários/i })).toBeEnabled();
    expect(within(proprio).getByRole('checkbox', { name: /relatórios/i })).toBeEnabled();
    fireEvent.click(within(proprio).getByRole('button', { name: 'Concluir' }));
    fireEvent.click(within(linhaSemVinculo).getByRole('button', { name: 'Permissões' }));
    const modal = screen.getByRole('dialog', { name: 'João Sem Vínculo' });
    expect(within(modal).getByText(/não está vinculado a nenhum setor/i)).toBeInTheDocument();
    expect(within(modal).queryByRole('checkbox')).not.toBeInTheDocument();
    fireEvent.click(within(modal).getByRole('button', { name: 'Concluir' }));
    expect(screen.queryByRole('button', { name: 'Editar' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cadastrar usuário' })).not.toBeInTheDocument();
  });
});
