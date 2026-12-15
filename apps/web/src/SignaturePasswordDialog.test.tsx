import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { SignaturePasswordDialog } from './SignaturePasswordDialog';

describe('SignaturePasswordDialog', () => {
  it('solicita a senha e confirma somente após o preenchimento', () => {
    const confirm = vi.fn();
    const change = vi.fn();
    const { rerender } = render(<SignaturePasswordDialog password="" error="" busy={false} onPasswordChange={change} onConfirm={confirm} onCancel={() => undefined} />);
    const input = screen.getByLabelText('Senha do usuário');
    expect(input).toHaveFocus();
    expect(screen.getByRole('button', { name: 'Confirmar assinatura' })).toBeDisabled();
    fireEvent.change(input, { target: { value: 'SenhaSegura@123!' } });
    expect(change).toHaveBeenCalledWith('SenhaSegura@123!');

    rerender(<SignaturePasswordDialog password="SenhaSegura@123!" error="" busy={false} onPasswordChange={change} onConfirm={confirm} onCancel={() => undefined} />);
    fireEvent.submit(screen.getByRole('button', { name: 'Confirmar assinatura' }).closest('form')!);
    expect(confirm).toHaveBeenCalledOnce();
  });

  it('exibe a falha de confirmação dentro do diálogo', () => {
    render(<SignaturePasswordDialog password="incorreta" error="Não foi possível confirmar sua identidade." busy={false} onPasswordChange={() => undefined} onConfirm={() => undefined} onCancel={() => undefined} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível confirmar sua identidade.');
  });
});
