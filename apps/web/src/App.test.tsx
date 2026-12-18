import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { clearApiCache } from './api';

afterEach(() => {
  cleanup();
  clearApiCache();
  window.history.replaceState({}, '', '/');
  vi.restoreAllMocks();
});

describe('App', () => {
  it('solicita autenticação quando não existe sessão', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(null, { status: 401 }));
    render(<App />);
    expect(await screen.findByRole('heading', { name: /comunicação interna/i })).toBeInTheDocument();
    expect(screen.getByLabelText(/^login$/i)).toBeInTheDocument();
  });

  it('mostra a tela de serviço indisponível quando a API não responde e volta ao login ao reconectar', async () => {
    let apiNoAr = false;
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => {
      if (!apiNoAr) return new Response('<html>502 Bad Gateway</html>', { status: 502 });
      return new Response(null, { status: 401 });
    });
    render(<App />);
    expect(await screen.findByRole('heading', { name: /serviço temporariamente indisponível/i })).toBeInTheDocument();
    expect(screen.queryByLabelText(/^login$/i)).not.toBeInTheDocument();
    expect(screen.getByText(/nova tentativa automática em \d+ s/i)).toBeInTheDocument();
    apiNoAr = true;
    fireEvent.click(screen.getByRole('button', { name: /tentar novamente/i }));
    expect(await screen.findByLabelText(/^login$/i)).toBeInTheDocument();
  });

  it('trata falha de rede como serviço indisponível', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));
    render(<App />);
    expect(await screen.findByRole('heading', { name: /serviço temporariamente indisponível/i })).toBeInTheDocument();
  });

  it('separa os cadastros organizacionais no módulo de Configurações', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/auth/session')) return new Response(JSON.stringify({
        user: { id: 'user-1', name: 'Administrador', email: 'admin@localhost.invalid', type: 'ADMIN', passwordResetRequired: false, mfaEnabled: true },
        currentUnitId: 'unit-1',
        availableUnits: [{ id: 'unit-1', name: 'Gabinete', secretariatName: 'Administração', isDefault: true }, { id: 'unit-2', name: 'Manutenção', secretariatName: 'Tecnologia', isDefault: false }],
        permissions: ['institution.manage', 'secretariats.manage', 'units.manage', 'users.manage', 'memberships.manage', 'permissions.manage', 'document_types.manage', 'reports.unit'],
        expiresAt: new Date(Date.now() + 60_000).toISOString(),
      }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.includes('/institution/branding')) return new Response(JSON.stringify({ legalName: 'Prefeitura Municipal de Paraíba do Sul', crestUrl: null }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.includes('/auth/unit')) return new Response(JSON.stringify({ currentUnitId: 'unit-2', permissions: ['institution.manage', 'secretariats.manage', 'units.manage', 'users.manage', 'memberships.manage', 'permissions.manage', 'document_types.manage', 'reports.unit'] }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.includes('/reports/unit')) return new Response(JSON.stringify({ period: { from: '2026-08-01T03:00:00.000Z', to: '2026-09-01T02:59:59.999Z' }, totals: { received: 4, sent: 3, acknowledged: 2, pendingAcknowledgement: 2, overdue: 1, averageAcknowledgementHours: 5.5 }, byType: [], pending: [] }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.includes('/documents-dashboard')) return new Response(JSON.stringify({ unread: 0, awaitingAcknowledgement: 0, dueSoon: 0, overdue: 0, drafts: 0, recent: [], notifications: [] }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (url.includes('/document-types')) return new Response(JSON.stringify([]), { status: 200, headers: { 'Content-Type': 'application/json' } });
      return new Response(JSON.stringify({
        secretariats: [{ id: 'secretariat-1', name: 'Administração', active: true }], units: [], users: [{ id: 'user-2', name: 'Maria da Silva', login: 'maria.silva', email: 'maria@exemplo.gov.br', registration: '123', jobTitle: 'Analista', active: true, type: 'USER', status: 'ACTIVE' }], memberships: [], permissions: [], permissionGrants: [], institution: null,
      }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    });

    render(<App />);
    const menuToggle = await screen.findByRole('button', { name: /fechar menu lateral/i });
    expect(menuToggle).toHaveAttribute('aria-expanded', 'true');
    fireEvent.click(menuToggle);
    expect(menuToggle).toHaveAttribute('aria-expanded', 'false');
    expect(menuToggle).toHaveAccessibleName(/abrir menu lateral/i);
    expect(screen.queryByRole('button', { name: /recolher menu lateral/i })).not.toBeInTheDocument();
    fireEvent.click(menuToggle);
    expect(menuToggle).toHaveAccessibleName(/fechar menu lateral/i);
    expect(screen.getByText('Prefeitura Municipal de Paraíba do Sul')).toBeInTheDocument();
    expect(screen.getByText('Administrador')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /^início$/i })).toHaveAttribute('aria-current', 'page');
    expect(screen.queryByRole('searchbox', { name: /buscar documentos/i })).not.toBeInTheDocument();
    const unitMenu = screen.getByRole('button', { name: /setor atual/i });
    expect(unitMenu).toHaveTextContent(/Gabinete\s*Administração/);
    fireEvent.click(unitMenu);
    expect(screen.getByRole('dialog', { name: /selecionar setor/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('option', { name: /manutenção.*tecnologia/i }));
    await waitFor(() => expect(screen.getByRole('button', { name: /setor atual/i })).toHaveTextContent(/Manutenção\s*Tecnologia/));
    // A navegação não aparece no endereço: a URL permanece fixa.
    expect(window.location.hash).toBe('');
    expect(window.location.pathname).toBe('/');
    const userMenu = screen.getByRole('button', { name: /abrir menu do usuário/i });
    fireEvent.click(userMenu);
    expect(screen.getByRole('menuitem', { name: /^sair$/i })).toBeInTheDocument();
    expect(screen.queryByText(/meu painel/i)).not.toBeInTheDocument();
    fireEvent.click(userMenu);
    const settings = await screen.findByRole('button', { name: /configurações/i });
    expect(screen.queryByRole('heading', { name: /^configurações$/i })).not.toBeInTheDocument();
    fireEvent.click(settings);
    expect(screen.getByRole('heading', { name: /olá, administrador/i })).toBeInTheDocument();
    expect(screen.queryByLabelText(/razão social/i)).not.toBeInTheDocument();
    expect(settings).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByRole('button', { name: /^setores$/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^geral$/i }));
    expect(await screen.findByLabelText(/razão social/i)).toBeRequired();
    // A UF é escolhida em lista com as 27 unidades federativas; dela vem o Estado do cabeçalho, sem campo próprio.
    const uf = screen.getByRole('combobox', { name: 'UF' });
    expect(uf.querySelectorAll('option')).toHaveLength(27);
    expect(uf).toHaveValue('RJ');
    expect(screen.getByRole('option', { name: 'RJ - Rio de Janeiro' })).toBeInTheDocument();
    expect(document.querySelector('[name="stateName"]')).toBeNull();
    expect(screen.getByRole('navigation', { name: /caminho da página/i })).toHaveTextContent('Configurações›Geral');
    fireEvent.click(screen.getByRole('button', { name: /^secretarias$/i }));
    expect(screen.getByRole('navigation', { name: /caminho da página/i })).toHaveTextContent('Configurações›Secretarias');
    // Cadastro de secretaria em modal, aberto pelo botão.
    expect(screen.queryByRole('textbox', { name: /^nome$/i })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /cadastrar nova secretaria/i }));
    expect(screen.getByRole('dialog', { name: /nova secretaria/i })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: /^nome$/i })).toBeRequired();
    expect(screen.queryByLabelText(/secretário/i)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /fechar cadastro/i }));
    expect(screen.getByRole('searchbox', { name: /pesquisar/i })).toHaveAttribute('placeholder', expect.stringMatching(/situação/i));
    expect(screen.getByLabelText(/resultados por página/i)).toHaveValue('10');
    expect(screen.getByRole('columnheader', { name: /^secretaria$/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^editar$/i }));
    expect(screen.getByRole('dialog', { name: /editar secretaria/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /fechar edição/i }));
    fireEvent.click(screen.getByRole('button', { name: /^usuários$/i }));
    // O formulário de cadastro fica oculto e abre em modal pelo botão.
    expect(screen.queryByLabelText(/^cpf$/i)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /cadastrar novo usuário/i }));
    expect(screen.getByRole('dialog', { name: /novo usuário/i })).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: /^login$/i })).toBeRequired();
    expect(screen.getByLabelText(/^cpf$/i)).toBeRequired();
    expect(screen.getByLabelText(/^cargo$/i)).toBeRequired();
    expect(screen.getByLabelText(/e-mail \(opcional\)/i)).not.toBeRequired();
    expect(screen.getByLabelText(/matrícula \(opcional\)/i)).not.toBeRequired();
    expect(screen.getByLabelText(/^situação$/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^tipo$/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /fechar cadastro/i }));
    expect(screen.getByRole('searchbox', { name: /pesquisar/i })).toHaveAttribute('placeholder', expect.stringMatching(/login/i));
    expect(screen.getByRole('columnheader', { name: /^login$/i })).toBeInTheDocument();
    expect(screen.queryByRole('columnheader', { name: /e-mail/i })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^editar$/i }));
    expect(screen.getByRole('dialog', { name: /editar usuário/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /fechar edição/i }));
    fireEvent.click(screen.getByRole('button', { name: /^tipos documentais$/i }));
    // O cadastro de tipo documental também abre em modal pelo botão.
    fireEvent.click(await screen.findByRole('button', { name: /cadastrar novo tipo documental/i }));
    expect(screen.getByRole('dialog', { name: /novo tipo documental/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /fechar cadastro/i }));
    expect(screen.getByRole('navigation', { name: /caminho da página/i })).toHaveTextContent('Configurações›Tipos documentais');
    fireEvent.click(screen.getByRole('button', { name: /^relatórios$/i }));
    expect(window.location.hash).toBe('');
    expect(await screen.findByText(/operacional do setor/i)).toBeInTheDocument();
    expect(await screen.findByText('5,5 h')).toBeInTheDocument();
  });

  it('ignora rotas digitadas no endereço e abre o Início', async () => {
    window.history.replaceState({}, '', '/#configuracoes/usuarios');
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/auth/session')) return new Response(JSON.stringify({
        user: { id: 'user-1', name: 'Servidora Teste', email: null, type: 'USER', passwordResetRequired: false, mfaEnabled: false },
        currentUnitId: 'unit-1', availableUnits: [{ id: 'unit-1', name: 'Gabinete', secretariatName: 'Administração', isDefault: true }],
        permissions: ['users.manage'], expiresAt: new Date(Date.now() + 60_000).toISOString(),
      }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      return new Response(JSON.stringify({ legalName: 'Prefeitura Municipal de Paraíba do Sul', crestUrl: null }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    });
    render(<App />);
    expect(await screen.findByRole('heading', { name: /olá, servidora/i })).toBeInTheDocument();
    expect(window.location.hash).toBe('');
    expect(screen.queryByLabelText(/^cpf$/i)).not.toBeInTheDocument();
  });

  it('não repete a consulta da marca institucional já carregada', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => String(input).includes('/auth/session')
      ? new Response(null, { status: 401 })
      : new Response(JSON.stringify({ legalName: 'Prefeitura Municipal de Paraíba do Sul', crestUrl: null }), { status: 200, headers: { 'Content-Type': 'application/json' } }));
    render(<App />);
    await screen.findByLabelText(/^login$/i);
    cleanup();
    render(<App />);
    await screen.findByLabelText(/^login$/i);
    const brandingCalls = fetchMock.mock.calls.filter(([input]) => String(input).includes('/institution/branding'));
    expect(brandingCalls).toHaveLength(1);
  });
});
