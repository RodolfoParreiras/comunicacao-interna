import { type FormEvent, useEffect, useRef, useState } from 'react';

const MIN_REASON = 10;
const MAX_REASON = 500;

// Cancelamento de documento enviado: irreversível, exige motivo (registrado no documento e na auditoria) e a senha do usuário.
export function CancelDocumentDialog({ documentLabel, error, busy, onConfirm, onCancel }: { documentLabel: string; error: string; busy: boolean; onConfirm: (reason: string, password: string) => void; onCancel: () => void }) {
  const [reason, setReason] = useState('');
  const [password, setPassword] = useState('');
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const trimmedReason = reason.trim();
  const valid = trimmedReason.length >= MIN_REASON && password.length > 0;

  useEffect(() => {
    reasonRef.current?.focus();
    const close = (event: KeyboardEvent) => { if (event.key === 'Escape' && !busy) onCancel(); };
    document.addEventListener('keydown', close);
    return () => document.removeEventListener('keydown', close);
  }, [busy, onCancel]);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (valid && !busy) onConfirm(trimmedReason, password);
  }

  return <div className="confirmation-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) onCancel(); }}>
    <section className="confirmation-dialog signature-password-dialog cancel-document-dialog" role="dialog" aria-modal="true" aria-labelledby="cancel-document-title" aria-describedby="cancel-document-description">
      <header><span className="confirmation-symbol danger" aria-hidden="true">!</span><div><h3 id="cancel-document-title">Cancelar documento</h3><p id="cancel-document-description">{documentLabel} deixará de circular e sairá das caixas de recebidos e enviados. Ele não é apagado: continua disponível em Cancelados, marcado como cancelado, e o número não é reaproveitado. Esta ação não pode ser desfeita.</p></div></header>
      <form onSubmit={submit}>
        <div className="signature-password-content">
          <label>Motivo do cancelamento<textarea ref={reasonRef} value={reason} rows={3} minLength={MIN_REASON} maxLength={MAX_REASON} required disabled={busy} placeholder="Ex.: documento enviado por engano, apenas para teste." onChange={(event) => setReason(event.target.value)} /></label>
          <small>{trimmedReason.length < MIN_REASON ? `Informe ao menos ${MIN_REASON} caracteres.` : `${trimmedReason.length}/${MAX_REASON} caracteres.`} O motivo fica visível a quem tem acesso ao documento e na auditoria.</small>
          <label>Senha do usuário<input type="password" value={password} maxLength={128} autoComplete="current-password" required disabled={busy} onChange={(event) => setPassword(event.target.value)} /></label>
          {error && <p className="form-error" role="alert">{error}</p>}
        </div>
        <footer><button type="button" className="secondary-action" disabled={busy} onClick={onCancel}>Voltar</button><button type="submit" className="danger-action" disabled={busy || !valid}>{busy ? 'Cancelando…' : 'Cancelar documento'}</button></footer>
      </form>
    </section>
  </div>;
}
