import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmationDialog } from './ConfirmationDialog';

describe('ConfirmationDialog', () => {
  it('oferece confirmação e cancelamento no padrão da aplicação', () => {
    const confirm = vi.fn(); const cancel = vi.fn();
    render(<ConfirmationDialog title="Confirmar operação" message="Esta ação ficará registrada." confirmLabel="Confirmar" onConfirm={confirm} onCancel={cancel} />);
    expect(screen.getByRole('alertdialog', { name: /confirmar operação/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /^confirmar$/i })); expect(confirm).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole('button', { name: /^cancelar$/i })); expect(cancel).toHaveBeenCalledOnce();
  });

  it('permite cancelar com a tecla Escape', () => {
    const cancel = vi.fn();
    render(<ConfirmationDialog title="Assinar" message="Confirme a assinatura." confirmLabel="Assinar" onConfirm={() => undefined} onCancel={cancel} />);
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(cancel).toHaveBeenCalledOnce();
  });
});
