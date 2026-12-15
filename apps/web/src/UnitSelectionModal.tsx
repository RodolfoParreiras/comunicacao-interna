import { useMemo, useState } from 'react';

export type SelectableUnit = { id: string; name: string; secretariatName: string; isDefault: boolean; readOnly?: boolean };

export const UNITS_PER_PAGE = 5;

const collator = new Intl.Collator('pt-BR', { sensitivity: 'base', numeric: true });

export function sortUnitsBySecretariat<T extends { name: string; secretariatName: string }>(units: T[]) {
  return [...units].sort((left, right) => collator.compare(left.secretariatName, right.secretariatName) || collator.compare(left.name, right.name));
}

export function UnitSelectionModal({ units, currentUnitId, switchingUnitId, onSelect, onClose }: { units: SelectableUnit[]; currentUnitId: string | null; switchingUnitId: string | null; onSelect: (unitId: string) => void; onClose: () => void }) {
  const sortedUnits = useMemo(() => sortUnitsBySecretariat(units), [units]);
  const pageCount = Math.max(1, Math.ceil(sortedUnits.length / UNITS_PER_PAGE));
  const [page, setPage] = useState(() => {
    const index = sortedUnits.findIndex((unit) => unit.id === currentUnitId);
    return index < 0 ? 1 : Math.floor(index / UNITS_PER_PAGE) + 1;
  });
  const currentPage = Math.min(page, pageCount);
  const start = (currentPage - 1) * UNITS_PER_PAGE;
  const pageUnits = sortedUnits.slice(start, start + UNITS_PER_PAGE);
  const busy = switchingUnitId !== null;

  return <div className="modal-backdrop unit-modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) onClose(); }}>
    <section className="unit-selection-modal" role="dialog" aria-modal="true" aria-labelledby="unit-selection-title">
      <header><div><p className="eyebrow">Contexto de trabalho</p><h2 id="unit-selection-title">Selecionar setor</h2><span>Escolha uma das unidades autorizadas para sua conta.</span></div><button type="button" aria-label="Fechar seleção de setor" disabled={busy} onClick={onClose}>×</button></header>
      <div className="unit-selection-list" role="listbox" aria-label="Setores autorizados">{pageUnits.map((unit) => {
        const active = unit.id === currentUnitId;
        return <button type="button" role="option" aria-selected={active} className={active ? 'active' : undefined} key={unit.id} disabled={active || busy} onClick={() => onSelect(unit.id)}><span className="unit-selection-indicator" aria-hidden="true" /><span><span className="unit-option-title"><strong>{unit.name}</strong>{unit.readOnly && <em className="read-only-badge">Apenas leitura</em>}</span><small>{unit.secretariatName}</small></span>{active && <b>Setor atual</b>}{switchingUnitId === unit.id && <b>Atualizando…</b>}</button>;
      })}</div>
      {pageCount > 1 && <footer className="unit-selection-footer"><span>Mostrando {start + 1} a {start + pageUnits.length} de {sortedUnits.length} setores</span><nav className="pagination" aria-label="Páginas de setores"><button type="button" disabled={currentPage === 1 || busy} onClick={() => setPage(currentPage - 1)}>Anterior</button><span>Página {currentPage} de {pageCount}</span><button type="button" disabled={currentPage === pageCount || busy} onClick={() => setPage(currentPage + 1)}>Próximo</button></nav></footer>}
    </section>
  </div>;
}
