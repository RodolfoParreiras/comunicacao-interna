import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignatureValidator } from './DocumentWorkspace';

describe('SignatureValidator', () => {
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

  it('mostra todos os assinantes do documento no validador público', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
      valid: true, validationCode: 'ABCDEF1234567890', documentNumber: '1/2026', typeName: 'Memorando', originName: 'Secretaria / Setor',
      signerName: 'Ana Souza', signerJobTitle: 'Diretora', signedAt: '2026-12-18T12:00:00Z', contentHash: 'a'.repeat(64), documentCancelledAt: null,
      signatures: [
        { signerName: 'Ana Souza', signerJobTitle: 'Diretora', signerUnitName: 'Setor de Tecnologia', signedAt: '2026-12-18T12:00:00Z', valid: true, current: true },
        { signerName: 'Bruno Lima', signerJobTitle: 'Secretário', signerUnitName: 'Gabinete', signedAt: '2026-12-18T13:00:00Z', valid: true, current: false },
      ],
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    render(<SignatureValidator code="ABCDEF1234567890" />);

    const lista = await screen.findByRole('region', { name: 'Assinaturas do documento (2)' });
    const itens = within(lista).getAllByRole('listitem');
    expect(itens).toHaveLength(2);
    expect(itens[0]).toHaveTextContent('Ana Souza');
    expect(itens[1]).toHaveTextContent('Bruno Lima');
    expect(itens[1]).toHaveTextContent('Secretário · Gabinete');
    expect(itens[1]).toHaveTextContent('Assinatura válida');
    // Os assinantes aparecem só na lista, sem repetir o assinante e a data no quadro de dados do documento.
    expect(screen.queryByText('Assinante')).toBeNull();
  });
});
