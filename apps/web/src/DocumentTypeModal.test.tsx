import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DocumentTypeAdmin } from './DocumentTypeAdmin';

const tipos = [{ id: 'tipo-1', name: 'Comunicação Interna', code: 'CI', numberingScope: 'UNIT', annualReset: true, active: true }];

describe('Cadastro de tipo documental em modal', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('esconde o formulário, cadastra pelo modal e mostra erros dentro dele', async () => {
    let falhar = true;
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => {
      if ((init?.method ?? 'GET') === 'GET') return new Response(JSON.stringify(tipos), { status: 200, headers: { 'Content-Type': 'application/json' } });
      if (falhar) { falhar = false; return new Response(JSON.stringify({ error: 'Código já cadastrado.' }), { status: 409, headers: { 'Content-Type': 'application/json' } }); }
      return new Response(JSON.stringify({ id: 'tipo-2' }), { status: 201, headers: { 'Content-Type': 'application/json' } });
    });
    render(<DocumentTypeAdmin />);
    await screen.findByText('Comunicação Interna');
    expect(screen.queryByLabelText(/escopo da sequência/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar novo tipo documental' }));
    const modal = screen.getByRole('dialog', { name: 'Novo tipo documental' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    fireEvent.change(within(modal).getByLabelText(/^nome$/i), { target: { value: 'Ofício' } });
    fireEvent.change(within(modal).getByLabelText(/^código$/i), { target: { value: 'OF' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar tipo documental' }));
    expect(await within(modal).findByRole('alert')).toHaveTextContent('Código já cadastrado.');

    fireEvent.click(within(modal).getByRole('button', { name: 'Cadastrar tipo documental' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const envio = fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST').at(-1);
    expect(JSON.parse(String(envio?.[1]?.body))).toMatchObject({ name: 'Ofício', code: 'OF', numberingScope: 'UNIT', annualReset: true, active: true });
  });
});
