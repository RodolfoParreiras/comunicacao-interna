import { type FormEvent, useEffect, useRef } from 'react';

export function SignaturePasswordDialog({ password, error, busy, onPasswordChange, onConfirm, onCancel }: { password: string; error: string; busy: boolean; onPasswordChange: (value: string) => void; onConfirm: () => void; onCancel: () => void }) {
  const passwordRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    passwordRef.current?.focus();
    const close = (event: KeyboardEvent) => { if (event.key === 'Escape' && !busy) onCancel(); };
    document.addEventListener('keydown', close);
    return () => document.removeEventListener('keydown', close);
  }, [busy, onCancel]);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (password && !busy) onConfirm();
  }

  return <div className="confirmation-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) onCancel(); }}>
    <section className="confirmation-dialog signature-password-dialog" role="dialog" aria-modal="true" aria-labelledby="signature-password-title" aria-describedby="signature-password-description">
      <header><span className="confirmation-symbol warning" aria-hidden="true">!</span><div><h3 id="signature-password-title">Assinar documento</h3><p id="signature-password-description">Confirme sua identidade para registrar a assinatura eletrônica desta versão.</p></div></header>
      <form onSubmit={submit}>
        <div className="signature-password-content">
          <label>Senha do usuário<input ref={passwordRef} type="password" value={password} minLength={1} maxLength={128} autoComplete="current-password" required disabled={busy} onChange={(event) => onPasswordChange(event.target.value)} /></label>
          <small>A senha será validada de forma segura e não será armazenada no documento.</small>
          {error && <p className="form-error" role="alert">{error}</p>}
        </div>
        <footer><button type="button" className="secondary-action" disabled={busy} onClick={onCancel}>Cancelar</button><button type="submit" className="warning-action" disabled={busy || !password}>{busy ? 'Confirmando…' : 'Confirmar assinatura'}</button></footer>
      </form>
    </section>
  </div>;
}
