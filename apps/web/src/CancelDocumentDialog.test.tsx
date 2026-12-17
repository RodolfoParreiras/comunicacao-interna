import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { CancelDocumentDialog } from './CancelDocumentDialog';

describe('CancelDocumentDialog', () => {
  afterEach(cleanup);

  it('exige motivo com ao menos 10 caracteres e a senha antes de cancelar', () => {
    const onConfirm = vi.fn();
    render(<CancelDocumentDialog documentLabel="O documento Memorando 1/2026" error="" busy={false} onConfirm={onConfirm} onCancel={vi.fn()} />);
    const confirmar = screen.getByRole('button', { name: 'Cancelar documento' });
    expect(confirmar).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Motivo do cancelamento'), { target: { value: '  curto  ' } });
    fireEvent.change(screen.getByLabelText('Senha do usuário'), { target: { value: 'Senha@123' } });
    expect(confirmar).toBeDisabled();

    fireEvent.change(screen.getByLabelText('Motivo do cancelamento'), { target: { value: '  Memorando enviado apenas para teste.  ' } });
    expect(confirmar).toBeEnabled();
    fireEvent.click(confirmar);
    expect(onConfirm).toHaveBeenCalledWith('Memorando enviado apenas para teste.', 'Senha@123');
  });

  it('mostra o erro devolvido pela API e permite voltar sem cancelar', () => {
    const onCancel = vi.fn();
    render(<CancelDocumentDialog documentLabel="O documento" error="Não foi possível confirmar sua identidade." busy={false} onConfirm={vi.fn()} onCancel={onCancel} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível confirmar sua identidade.');
    fireEvent.click(screen.getByRole('button', { name: 'Voltar' }));
    expect(onCancel).toHaveBeenCalled();
  });
});
