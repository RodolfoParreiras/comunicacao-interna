import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConsentAcceptance, ConsentTermsAdmin } from './ConsentTermsAdmin';
import { defaultConsentTermContent, defaultConsentTermTitle } from './consentTermTemplate';

const termo = { id: 'termo-2', version: 2, title: 'Termo de uso', content: 'Ao usar o sistema, o servidor declara ciência das regras.', publishedAt: '2026-12-15T12:00:00.000Z' };
const resposta = (corpo: unknown, status = 200) => new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

describe('Termo de consentimento', () => {
  afterEach(() => { cleanup(); vi.restoreAllMocks(); });

  it('só registra o aceite depois de marcar a concordância', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(resposta({ version: 2, acceptedAt: '2026-12-15T13:00:00.000Z' }, 201));
    const aceito = vi.fn();
    render(<ConsentAcceptance term={termo} userName="Ana" onAccepted={aceito} onOutdated={vi.fn()} onLogout={vi.fn()} />);
    expect(screen.getByRole('heading', { name: 'Termo de uso' })).toBeInTheDocument();
    expect(screen.getByText(/declara ciência das regras/)).toBeInTheDocument();
    const botao = screen.getByRole('button', { name: 'Concordar e continuar' });
    expect(botao).toBeDisabled();
    fireEvent.click(screen.getByRole('checkbox', { name: /li e concordo .*versão 2/i }));
    fireEvent.click(botao);
    await waitFor(() => expect(aceito).toHaveBeenCalled());
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(String(url)).toContain('/v1/consent-terms/termo-2/acceptance');
    expect(init?.method).toBe('POST');
  });

  it('recarrega a versão vigente quando o termo foi atualizado durante a leitura', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(resposta({ error: 'O termo foi atualizado. Leia a versão vigente antes de concordar.' }, 409));
    const desatualizado = vi.fn();
    render(<ConsentAcceptance term={termo} userName="Ana" onAccepted={vi.fn()} onOutdated={desatualizado} onLogout={vi.fn()} />);
    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: 'Concordar e continuar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('O termo foi atualizado');
    expect(desatualizado).toHaveBeenCalled();
  });

  it('sugere o texto padrão na primeira publicação', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(resposta({ items: [] }));
    render(<ConsentTermsAdmin />);
    fireEvent.click(await screen.findByRole('button', { name: 'Publicar termo' }));
    const modal = screen.getByRole('dialog', { name: 'Primeira versão (v1)' });
    expect(within(modal).getByLabelText(/título/i)).toHaveValue(defaultConsentTermTitle);
    expect(within(modal).getByLabelText(/texto do termo/i)).toHaveValue(defaultConsentTermContent);
    expect(defaultConsentTermContent.length).toBeLessThan(50000);
  });

  it('publica nova versão a partir da vigente e indica que os aceites ficam na auditoria', async () => {
    const vigente = { ...termo, contentHash: 'a'.repeat(64), publishedByName: 'Gestora', current: true };
    let versoes = [vigente];
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => {
      if (init?.method === 'POST') {
        const corpo = JSON.parse(String(init.body)) as { title: string; content: string };
        const nova = { ...vigente, id: 'termo-3', version: 3, title: corpo.title, content: corpo.content };
        versoes = [nova, { ...vigente, current: false }];
        return resposta(nova, 201);
      }
      return resposta({ items: versoes });
    });
    render(<ConsentTermsAdmin />);
    expect(await screen.findByText(/Versão 2 · publicada em/)).toBeInTheDocument();
    expect(screen.getByText(/registrado na Auditoria/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /aceites|quem aceitou/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Publicar nova versão' }));
    const modal = screen.getByRole('dialog', { name: 'Nova versão (v3)' });
    expect(modal.parentElement).toHaveClass('blurred-backdrop');
    expect(within(modal).getByLabelText(/texto do termo/i)).toHaveValue(termo.content);
    expect(within(modal).getByText(/todos os usuários precisarão aceitá-la novamente/i)).toBeInTheDocument();
    fireEvent.click(within(modal).getByRole('button', { name: 'Usar texto padrão' }));
    expect(within(modal).getByLabelText(/texto do termo/i)).toHaveValue(defaultConsentTermContent);
    fireEvent.change(within(modal).getByLabelText(/texto do termo/i), { target: { value: 'Novo texto do termo de uso, revisado pela procuradoria.' } });
    fireEvent.click(within(modal).getByRole('button', { name: 'Publicar versão' }));
    expect(await screen.findByText(/Versão 3 publicada/)).toBeInTheDocument();
    const envio = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ title: defaultConsentTermTitle, content: 'Novo texto do termo de uso, revisado pela procuradoria.' });
    expect(screen.getByText('Substituída')).toBeInTheDocument();
  });
});
