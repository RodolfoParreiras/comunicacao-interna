import { useEffect, useId, useMemo, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';

export type SearchOption = { value: string; label: string; hint?: string };

/** Compara sem acentos nem maiúsculas: "seguranca" encontra "Segurança". */
export function normalizeSearch(text: string): string {
  return text.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}

type Props = {
  options: SearchOption[];
  /** Controlado; sem `value`, usa `defaultValue` e guarda o valor internamente (formulários com FormData). */
  value?: string;
  defaultValue?: string;
  onChange?: (value: string) => void;
  /** Nome do campo oculto enviado no FormData. */
  name?: string;
  placeholder?: string;
  required?: boolean;
  disabled?: boolean;
  emptyText?: string;
  /** Modo "adicionar": o campo volta a ficar vazio após cada escolha (listas de vários itens). */
  clearOnSelect?: boolean;
};

/**
 * Seletor com busca por digitação (combobox acessível). Substitui o <select> sempre que a lista tem setores,
 * secretarias, usuários ou outras opções numerosas. Fica dentro de <label>, que dá o nome acessível ao campo.
 */
export function SearchSelect({ options, value, defaultValue, onChange, name, placeholder = 'Digite para buscar', required = false, disabled = false, emptyText = 'Nenhuma opção encontrada.', clearOnSelect = false }: Props) {
  const [internal, setInternal] = useState(defaultValue ?? '');
  const current = value ?? internal;
  const selected = clearOnSelect ? undefined : options.find((option) => option.value === current);
  const [query, setQuery] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const listId = useId();
  const inputRef = useRef<HTMLInputElement>(null);
  const listRef = useRef<HTMLUListElement>(null);

  const filtered = useMemo(() => {
    const term = normalizeSearch(query ?? '');
    return term ? options.filter((option) => normalizeSearch(`${option.label} ${option.hint ?? ''}`).includes(term)) : options;
  }, [options, query]);

  useEffect(() => {
    inputRef.current?.setCustomValidity(required && !selected ? 'Selecione uma opção da lista.' : '');
  }, [required, selected]);

  useEffect(() => {
    if (!open) return;
    listRef.current?.querySelector<HTMLElement>(`[data-index="${active}"]`)?.scrollIntoView?.({ block: 'nearest' });
  }, [active, open]);

  function choose(option: SearchOption) {
    if (value === undefined && !clearOnSelect) setInternal(option.value);
    onChange?.(option.value);
    setQuery(null);
    setOpen(false);
    setActive(0);
  }

  function close() { setOpen(false); setQuery(null); setActive(0); }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      if (!open) { setOpen(true); return; }
      const step = event.key === 'ArrowDown' ? 1 : -1;
      setActive((index) => filtered.length ? (index + step + filtered.length) % filtered.length : 0);
    } else if (event.key === 'Enter') {
      if (open && filtered[active]) { event.preventDefault(); choose(filtered[active]); }
    } else if (event.key === 'Escape') {
      // Fecha só a lista, sem fechar o modal em volta.
      if (open) { event.preventDefault(); event.stopPropagation(); close(); }
    } else if (event.key === 'Tab') {
      close();
    }
  }

  const activeOption = open ? filtered[active] : undefined;
  return <div className={`search-select${open ? ' open' : ''}`}>
    <input
      ref={inputRef}
      type="text"
      role="combobox"
      aria-expanded={open}
      aria-controls={listId}
      aria-autocomplete="list"
      aria-activedescendant={activeOption ? `${listId}-${active}` : undefined}
      autoComplete="off"
      spellCheck={false}
      disabled={disabled}
      required={required}
      placeholder={selected ? selected.label : placeholder}
      value={query ?? selected?.label ?? ''}
      onFocus={(event) => { event.currentTarget.select(); setOpen(true); }}
      onClick={() => setOpen(true)}
      onBlur={close}
      onChange={(event) => { setQuery(event.target.value); setOpen(true); setActive(0); }}
      onKeyDown={onKeyDown}
    />
    {name && <input type="hidden" name={name} value={current} />}
    {open && !disabled && <ul ref={listRef} id={listId} role="listbox" className="search-select-list">
      {filtered.length === 0 ? <li className="search-select-empty" role="presentation">{emptyText}</li> : filtered.map((option, index) => <li
        key={option.value || '__vazio'}
        id={`${listId}-${index}`}
        data-index={index}
        role="option"
        aria-selected={option.value === current && !clearOnSelect}
        className={index === active ? 'active' : undefined}
        onMouseDown={(event) => { event.preventDefault(); choose(option); }}
        onMouseEnter={() => setActive(index)}
      ><span>{option.label}</span>{option.hint && <small>{option.hint}</small>}</li>)}
    </ul>}
  </div>;
}
