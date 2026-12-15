import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Documents } from './DocumentWorkspace';
import { SearchSelect } from './SearchSelect';
import { chooseOption } from './test/searchSelect';

const setores = [
  { value: 'u1', label: 'Gabinete', hint: 'Secretaria de Administração' },
  { value: 'u2', label: 'Protocolo', hint: 'Secretaria de Administração' },
  { value: 'u3', label: 'Segurança da Informação', hint: 'Secretaria de Tecnologia' },
];

function Controlado() {
  const [valor, setValor] = useState('');
  return <label>Setor<SearchSelect value={valor} onChange={setValor} options={setores} /><output>{valor}</output></label>;
}

describe('Seletor com busca por digitação', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('filtra sem acentos, pelo nome ou pela secretaria, e escolhe pelo teclado', () => {
    render(<Controlado />);
    const campo = screen.getByRole('combobox', { name: 'Setor' });
    fireEvent.focus(campo);
    expect(screen.getAllByRole('option')).toHaveLength(3);
    fireEvent.change(campo, { target: { value: 'seguranca' } });
    expect(screen.getAllByRole('option').map((opcao) => opcao.textContent)).toEqual(['Segurança da InformaçãoSecretaria de Tecnologia']);
    fireEvent.change(campo, { target: { value: 'administracao' } });
    expect(screen.getAllByRole('option')).toHaveLength(2);
    fireEvent.keyDown(campo, { key: 'ArrowDown' });
    fireEvent.keyDown(campo, { key: 'Enter' });
    expect(screen.getByText('u2', { selector: 'output' })).toBeInTheDocument();
    expect(campo).toHaveValue('Protocolo');
    fireEvent.change(campo, { target: { value: 'inexistente' } });
    expect(screen.getByText('Nenhuma opção encontrada.')).toBeInTheDocument();
  });

  it('envia o valor escolhido no formulário e exige uma opção da lista quando obrigatório', () => {
    const enviar = vi.fn((evento: React.FormEvent<HTMLFormElement>) => { evento.preventDefault(); return new FormData(evento.currentTarget).get('unitId'); });
    render(<form onSubmit={enviar}><label>Setor<SearchSelect name="unitId" required options={setores} /></label><button type="submit">Salvar</button></form>);
    const campo = screen.getByRole('combobox', { name: 'Setor' });
    expect((campo as HTMLInputElement).validity.valid).toBe(false);
    chooseOption(campo, 'Gabinete', 'gab');
    expect((campo as HTMLInputElement).validity.valid).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }));
    expect(enviar.mock.results[0]?.value).toBe('u1');
  });
});

const detalhe = {
  id: 'doc-1', documentTypeId: 'tipo-1', documentNumber: null, subject: 'Pedido de compra', content: '<p>Texto</p>', versionNumber: 1,
  status: 'DRAFT', deadline: null, sendToAllUnits: false, originUnitName: 'Gabinete', originSecretariatName: 'Administração', originAcronym: 'GAB',
  createdByName: 'Ana', createdByJobTitle: null, typeName: 'Memorando', sentAt: null, updatedAt: '2026-12-15T12:00:00.000Z',
  recipients: [], signatures: [], attachments: [], acknowledgements: [], acknowledgedByCurrentUser: false, replies: [], replyTo: null,
  signatureRequests: [], viewer: { isAuthor: true, isRecipient: false, canSign: true, signedByCurrentUser: false, pendingSignatureRequest: false },
  issuedInstitution: null,
};
const opcoes = {
  documentTypes: [{ id: 'tipo-1', name: 'Memorando', templateBody: null }],
  units: [
    { id: 'u1', name: 'Gabinete', secretariatName: 'Administração' },
    { id: 'u2', name: 'Protocolo', secretariatName: 'Administração' },
    { id: 'u3', name: 'Tesouraria', secretariatName: 'Fazenda' },
    { id: 'u4', name: 'Arquivo', secretariatName: 'Administração', readOnly: true },
  ],
};

describe('Solicitação de assinatura a vários setores', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('busca setores digitando e solicita a assinatura de mais de um setor de uma vez', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const corpo = url.includes('/documents/options') ? opcoes : url.includes('/documents/doc-1') ? detalhe : { items: [], total: 0, page: 1, pageSize: 10 };
      return (init?.method ?? 'GET') === 'GET'
        ? new Response(JSON.stringify(corpo), { status: 200, headers: { 'Content-Type': 'application/json' } })
        : new Response(null, { status: 201 });
    });
    render(<Documents box="drafts" quickFilter={undefined} openDocumentId="doc-1" onBoxChange={() => undefined} onEditDraft={() => undefined} canSign canRespond branding={{ legalName: 'Prefeitura', crestUrl: null }} />);
    const campo = await screen.findByRole('combobox', { name: 'Setores que devem assinar' });
    fireEvent.focus(campo);
    // Setores somente leitura não podem assinar.
    expect(within(screen.getByRole('listbox')).getAllByRole('option').map((opcao) => opcao.textContent)).not.toContain('ArquivoAdministração');
    chooseOption(campo, 'Protocolo', 'proto');
    chooseOption(campo, 'Tesouraria', 'fazenda');
    const escolhidos = screen.getByText('2 setor(es) a convidar para assinar').parentElement as HTMLElement;
    expect(within(escolhidos).getByText('Protocolo')).toBeInTheDocument();
    expect(within(escolhidos).getByText('Tesouraria')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Solicitar assinatura (2)' }));
    await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true));
    const envio = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(String(envio?.[0])).toContain('/v1/documents/doc-1/signature-requests');
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ unitIds: ['u2', 'u3'] });
    expect(await screen.findByText('Assinatura solicitada a 2 setores.')).toBeInTheDocument();
  });
});
