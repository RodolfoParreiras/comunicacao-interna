import { useEffect, useRef, useState } from 'react';
import { applyInlineStyles } from './inline-styles';

type CommandButton = { command: string; label: string; title: string; value?: string };
const commands: CommandButton[] = [
  { command: 'undo', label: '↶', title: 'Desfazer' },
  { command: 'redo', label: '↷', title: 'Refazer' },
  { command: 'bold', label: 'B', title: 'Negrito' },
  { command: 'italic', label: 'I', title: 'Itálico' },
  { command: 'underline', label: 'U', title: 'Sublinhado' },
  { command: 'justifyLeft', label: '', title: 'Alinhar à esquerda' },
  { command: 'justifyCenter', label: '', title: 'Centralizar' },
  { command: 'justifyRight', label: '', title: 'Alinhar à direita' },
  { command: 'justifyFull', label: '', title: 'Justificar' },
  { command: 'insertUnorderedList', label: '• Lista', title: 'Lista com marcadores' },
  { command: 'insertOrderedList', label: '1. Lista', title: 'Lista numerada' },
];

function AlignmentIcon({ command }: { command: string }) {
  const lines = command === 'justifyLeft'
    ? [[3, 21], [3, 16], [3, 21], [3, 13]]
    : command === 'justifyCenter'
      ? [[3, 21], [6, 18], [3, 21], [8, 16]]
      : command === 'justifyRight'
        ? [[3, 21], [8, 21], [3, 21], [11, 21]]
        : [[3, 21], [3, 21], [3, 21], [3, 21]];
  return <svg className="alignment-icon" aria-hidden="true" viewBox="0 0 24 24">{lines.map(([x1, x2], index) => <path key={index} d={`M${x1} ${5 + index * 4.5}H${x2}`} />)}</svg>;
}

function ToolbarIcon({ name }: { name: string }) {
  if (name.startsWith('justify')) return <AlignmentIcon command={name} />;
  if (name === 'undo' || name === 'redo') return <svg className="toolbar-icon" aria-hidden="true" viewBox="0 0 24 24"><path d={name === 'undo' ? 'M9 8 5 12l4 4M5 12h8a5 5 0 0 1 5 5' : 'm15 8 4 4-4 4m4-4h-8a5 5 0 0 0-5 5'} /></svg>;
  if (name === 'bold' || name === 'italic' || name === 'underline') return <svg className={`toolbar-icon text-style-icon ${name}`} aria-hidden="true" viewBox="0 0 24 24"><text x="12" y="17" textAnchor="middle">{name === 'bold' ? 'B' : name === 'italic' ? 'I' : 'U'}</text>{name === 'underline' && <path d="M7 20h10" />}</svg>;
  if (name === 'insertUnorderedList') return <svg className="toolbar-icon" aria-hidden="true" viewBox="0 0 24 24"><circle cx="5" cy="7" r="1" /><circle cx="5" cy="12" r="1" /><circle cx="5" cy="17" r="1" /><path d="M9 7h10M9 12h10M9 17h10" /></svg>;
  if (name === 'insertOrderedList') return <svg className="toolbar-icon ordered-list-icon" aria-hidden="true" viewBox="0 0 24 24"><text x="5" y="9">1</text><text x="5" y="15">2</text><text x="5" y="21">3</text><path d="M10 7h9M10 13h9M10 19h9" /></svg>;
  if (name === 'link') return <svg className="toolbar-icon" aria-hidden="true" viewBox="0 0 24 24"><path d="m9.5 14.5 5-5M8 17H6.5a4 4 0 0 1 0-8H10m4-2h3.5a4 4 0 0 1 0 8H14" /></svg>;
  if (name === 'image') return <svg className="toolbar-icon" aria-hidden="true" viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="2" /><circle cx="8" cy="9" r="1.5" /><path d="m5 18 5-5 3 3 2-2 4 4" /></svg>;
  if (name === 'table') return <svg className="toolbar-icon" aria-hidden="true" viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="1" /><path d="M3 10h18M3 15h18M9 4v16M15 4v16" /></svg>;
  return <svg className="toolbar-icon clear-format-icon" aria-hidden="true" viewBox="0 0 24 24"><path d="M5 6h11M10.5 6 8 17M5 17h7M15 14l5 5m0-5-5 5" /></svg>;
}

export function RichTextEditor({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const rootRef = useRef<HTMLDivElement>(null);
  const editorRef = useRef<HTMLDivElement>(null);
  const imageInputRef = useRef<HTMLInputElement>(null);
  const activeTableCellRef = useRef<HTMLTableCellElement | null>(null);
  const selectionRef = useRef<Range | null>(null);
  const [openMenu, setOpenMenu] = useState<string | null>(null);
  const [sourceMode, setSourceMode] = useState(false);
  const [tableGridOpen, setTableGridOpen] = useState(false);
  const [tableGridSelection, setTableGridSelection] = useState({ rows: 1, columns: 1 });
  const [tableContext, setTableContext] = useState<{ x: number; y: number } | null>(null);
  useEffect(() => {
    const editor = editorRef.current;
    if (editor && editor.innerHTML !== value && document.activeElement !== editor) editor.innerHTML = value;
    applyInlineStyles(editor);
  }, [value, sourceMode]);
  useEffect(() => {
    function closeMenu(event: PointerEvent) { if (!rootRef.current?.contains(event.target as Node)) { setOpenMenu(null); setTableContext(null); } }
    function closeWithEscape(event: KeyboardEvent) { if (event.key === 'Escape') { setOpenMenu(null); setTableContext(null); } }
    document.addEventListener('pointerdown', closeMenu); document.addEventListener('keydown', closeWithEscape);
    return () => { document.removeEventListener('pointerdown', closeMenu); document.removeEventListener('keydown', closeWithEscape); };
  }, []);
  function saveSelection() {
    const editor = editorRef.current; const selection = window.getSelection();
    if (!editor || !selection?.rangeCount) return;
    const range = selection.getRangeAt(0); const container = range.commonAncestorContainer.nodeType === Node.TEXT_NODE ? range.commonAncestorContainer.parentNode : range.commonAncestorContainer;
    if (container && editor.contains(container)) selectionRef.current = range.cloneRange();
  }
  function restoreSelection() {
    const selection = window.getSelection();
    if (!selectionRef.current || !selection) return;
    selection.removeAllRanges(); selection.addRange(selectionRef.current);
  }
  function execute(command: string, commandValue?: string) {
    editorRef.current?.focus(); restoreSelection();
    document.execCommand(command, false, commandValue);
    applyInlineStyles(editorRef.current);
    onChange(editorRef.current?.innerHTML ?? '');
    saveSelection();
  }
  function insertLink() {
    saveSelection();
    const url = window.prompt('Informe o endereço completo do link (https://):');
    if (url && /^https?:\/\//i.test(url)) execute('createLink', url);
  }
  function insertTable(rows = 2, columns = 2) {
    const header = `<tr>${Array.from({ length: columns }, () => '<th>Título</th>').join('')}</tr>`;
    const body = Array.from({ length: Math.max(0, rows - 1) }, () => `<tr>${Array.from({ length: columns }, () => '<td><br></td>').join('')}</tr>`).join('');
    execute('insertHTML', `<table><thead>${header}</thead><tbody>${body}</tbody></table><p><br></p>`);
  }
  function insertPrompt(label: string, template: (input: string) => string) {
    const input = window.prompt(label)?.trim(); if (input) execute('insertHTML', template(input));
  }
  async function pasteText() {
    try { execute('insertText', await navigator.clipboard.readText()); }
    catch { window.alert('O navegador bloqueou a área de transferência. Use Ctrl+V dentro do documento.'); }
  }
  function findAndReplace() {
    const search = window.prompt('Localizar no documento:'); if (!search) return;
    const replacement = window.prompt(`Substituir “${search}” por:`, '') ?? '';
    const editor = editorRef.current; if (!editor) return;
    const walker = document.createTreeWalker(editor, NodeFilter.SHOW_TEXT); let node = walker.nextNode(); let changes = 0;
    while (node) { if (node.textContent?.includes(search)) { node.textContent = node.textContent.split(search).join(replacement); changes += 1; } node = walker.nextNode(); }
    if (changes) onChange(editor.innerHTML); else window.alert('Texto não encontrado.');
  }
  function applyLineHeight() {
    const height = window.prompt('Altura da linha (ex.: 1.5, 2):', '1.5'); if (!height || !/^([1-3](\.\d)?)$/.test(height)) return;
    restoreSelection(); const selection = window.getSelection(); const node = selection?.anchorNode?.parentElement; const block = node?.closest('p,h1,h2,h3,blockquote,li') as HTMLElement | null;
    if (block) { block.style.lineHeight = height; onChange(editorRef.current?.innerHTML ?? ''); }
  }
  function tableAction(action: 'rowAbove' | 'rowBelow' | 'columnLeft' | 'columnRight' | 'deleteRow' | 'deleteColumn' | 'deleteTable') {
    restoreSelection(); const selectionNode = window.getSelection()?.anchorNode; const selectionElement = selectionNode instanceof Element ? selectionNode : selectionNode?.parentElement; const cell = activeTableCellRef.current ?? selectionElement?.closest('td,th') as HTMLTableCellElement | null; const table = cell?.closest('table');
    if (!cell || !table) { window.alert('Posicione o cursor dentro de uma tabela.'); return; }
    if (action === 'rowAbove' || action === 'rowBelow') { const row = cell.parentElement as HTMLTableRowElement; const created = row.cloneNode(true) as HTMLTableRowElement; created.querySelectorAll('td,th').forEach((item) => { item.innerHTML = '<br>'; }); if (action === 'rowAbove') row.before(created); else row.after(created); }
    if (action === 'columnLeft' || action === 'columnRight') { const index = cell.cellIndex; table.querySelectorAll('tr').forEach((row) => { const source = row.children[index] as HTMLTableCellElement | undefined; const created = document.createElement(source?.tagName.toLowerCase() === 'th' ? 'th' : 'td'); created.innerHTML = '<br>'; if (action === 'columnLeft') source?.before(created); else source?.after(created); }); }
    if (action === 'deleteRow') cell.parentElement?.remove();
    if (action === 'deleteColumn') { const index = cell.cellIndex; table.querySelectorAll('tr').forEach((row) => row.children[index]?.remove()); }
    if (action === 'deleteTable') table.remove();
    onChange(editorRef.current?.innerHTML ?? ''); setTableContext(null); activeTableCellRef.current = null;
  }
  function run(action: () => void | Promise<void>) { setOpenMenu(null); void action(); }
  const menus: Array<{ name: string; items: Array<{ label: string; shortcut?: string; action?: () => void | Promise<void>; separator?: boolean; tableGrid?: boolean }> }> = [
    { name: 'Editar', items: [
      { label: 'Desfazer', shortcut: 'Ctrl+Z', action: () => execute('undo') }, { label: 'Refazer', shortcut: 'Ctrl+Y', action: () => execute('redo') }, { label: '', separator: true },
      { label: 'Recortar', shortcut: 'Ctrl+X', action: () => execute('cut') }, { label: 'Copiar', shortcut: 'Ctrl+C', action: () => execute('copy') }, { label: 'Colar como texto', shortcut: 'Ctrl+V', action: pasteText },
      { label: '', separator: true }, { label: 'Selecionar tudo', shortcut: 'Ctrl+A', action: () => execute('selectAll') }, { label: 'Localizar e substituir…', shortcut: 'Ctrl+F', action: findAndReplace },
    ] },
    { name: 'Inserir', items: [
      { label: 'Imagem…', action: () => imageInputRef.current?.click() }, { label: 'Link…', shortcut: 'Ctrl+K', action: insertLink },
      { label: '', separator: true }, { label: 'Caractere especial…', action: () => insertPrompt('Digite ou cole o caractere especial:', (text) => text) },
      { label: 'Linha horizontal', action: () => execute('insertHorizontalRule') },
      { label: 'Espaço não separável', action: () => execute('insertHTML', '&nbsp;') }, { label: 'Âncora…', action: () => insertPrompt('Nome da âncora:', (name) => `<span id="${name.replace(/[^a-zA-Z0-9_-]/g, '')}"></span>`) },
      { label: 'Data e hora', action: () => execute('insertText', new Date().toLocaleString('pt-BR')) },
    ] },
    { name: 'Formatar', items: [
      { label: 'Negrito', shortcut: 'Ctrl+B', action: () => execute('bold') }, { label: 'Itálico', shortcut: 'Ctrl+I', action: () => execute('italic') }, { label: 'Sublinhado', shortcut: 'Ctrl+U', action: () => execute('underline') },
      { label: 'Tachado', action: () => execute('strikeThrough') }, { label: 'Sobrescrito', action: () => execute('superscript') }, { label: 'Subscrito', action: () => execute('subscript') }, { label: 'Monoespaçada', action: () => execute('fontName', 'Courier New') },
      { label: '', separator: true }, { label: 'Parágrafo', action: () => execute('formatBlock', 'p') }, { label: 'Título 1', action: () => execute('formatBlock', 'h1') }, { label: 'Título 2', action: () => execute('formatBlock', 'h2') },
      { label: 'Fonte…', action: () => { const font = window.prompt('Nome da fonte:', 'Arial'); if (font) execute('fontName', font); } }, { label: 'Tamanho da fonte…', action: () => { const size = window.prompt('Tamanho de 1 a 7:', '3'); if (size && /^[1-7]$/.test(size)) execute('fontSize', size); } },
      { label: 'Alinhar à esquerda', action: () => execute('justifyLeft') }, { label: 'Centralizar', action: () => execute('justifyCenter') }, { label: 'Alinhar à direita', action: () => execute('justifyRight') }, { label: 'Justificar', action: () => execute('justifyFull') }, { label: 'Altura da linha…', action: applyLineHeight },
      { label: 'Cor do texto…', action: () => { const color = window.prompt('Cor hexadecimal:', '#000000'); if (color && /^#[0-9a-f]{6}$/i.test(color)) execute('foreColor', color); } },
      { label: 'Cor do fundo…', action: () => { const color = window.prompt('Cor hexadecimal:', '#ffff00'); if (color && /^#[0-9a-f]{6}$/i.test(color)) execute('hiliteColor', color); } },
      { label: 'Limpar formatação', action: () => execute('removeFormat') },
    ] },
    { name: 'Ferramentas', items: [
      { label: sourceMode ? 'Editor visual' : 'Código-fonte', action: () => setSourceMode((current) => !current) },
      { label: 'Contador de palavras', action: () => { const text = editorRef.current?.innerText.trim() ?? ''; const words = text ? text.split(/\s+/).length : 0; window.alert(`${words} palavra(s) · ${text.length} caractere(s)`); } },
    ] },
    { name: 'Tabela', items: [
      { label: 'Inserir tabela', tableGrid: true }, { label: '', separator: true },
      { label: 'Adicionar linha acima', action: () => tableAction('rowAbove') }, { label: 'Adicionar linha abaixo', action: () => tableAction('rowBelow') }, { label: 'Excluir linha', action: () => tableAction('deleteRow') },
      { label: '', separator: true }, { label: 'Adicionar coluna à esquerda', action: () => tableAction('columnLeft') }, { label: 'Adicionar coluna à direita', action: () => tableAction('columnRight') }, { label: 'Excluir coluna', action: () => tableAction('deleteColumn') },
      { label: '', separator: true }, { label: 'Excluir tabela', action: () => tableAction('deleteTable') },
    ] },
    { name: 'Ajuda', items: [{ label: 'Atalhos do editor', action: () => window.alert('Ctrl+B: negrito\nCtrl+I: itálico\nCtrl+U: sublinhado\nCtrl+Z: desfazer\nCtrl+Y: refazer\nCtrl+A: selecionar tudo') }] },
  ];
  function insertImage(file?: File) {
    if (!file) return;
    if (!['image/png', 'image/jpeg'].includes(file.type) || file.size > 250 * 1024) {
      window.alert('Use uma imagem PNG ou JPEG de até 250 KB.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => { if (typeof reader.result === 'string') execute('insertHTML', `<p style="text-align:center"><img src="${reader.result}" alt="Imagem inserida no documento"></p><p><br></p>`); };
    reader.readAsDataURL(file);
  }
  return <div className="rich-editor" ref={rootRef}>
    <div className="rich-editor-menubar">{menus.map((menu) => <div className="editor-menu" key={menu.name}><button type="button" aria-haspopup="menu" aria-expanded={openMenu === menu.name} className={openMenu === menu.name ? 'active' : undefined} onClick={() => { setTableContext(null); setTableGridOpen(false); setOpenMenu((current) => current === menu.name ? null : menu.name); }}>{menu.name}</button>{openMenu === menu.name && <div className={`editor-menu-panel ${menu.name === 'Tabela' && tableGridOpen ? 'table-picker-panel' : ''}`} role="menu">{menu.name === 'Tabela' && tableGridOpen ? <div className="table-picker-view"><button type="button" className="table-picker-back" onClick={() => setTableGridOpen(false)}>‹ Voltar</button><span>Selecione linhas e colunas</span><div className="table-size-grid">{Array.from({ length: 100 }, (_, cellIndex) => { const row = Math.floor(cellIndex / 10) + 1; const column = (cellIndex % 10) + 1; const selected = row <= tableGridSelection.rows && column <= tableGridSelection.columns; return <button key={cellIndex} type="button" className={selected ? 'selected' : undefined} aria-label={`Inserir tabela com ${row} linha(s) e ${column} coluna(s)`} onMouseEnter={() => setTableGridSelection({ rows: row, columns: column })} onFocus={() => setTableGridSelection({ rows: row, columns: column })} onClick={() => run(() => insertTable(row, column))} />; })}</div><strong>{tableGridSelection.rows} × {tableGridSelection.columns}</strong></div> : menu.items.map((item, index) => item.separator ? <hr key={index} /> : <button key={`${item.label}-${index}`} type="button" role="menuitem" onMouseDown={(event) => event.preventDefault()} onClick={() => item.tableGrid ? setTableGridOpen(true) : item.action && run(item.action)}><span>{item.label}</span>{item.tableGrid ? <b>›</b> : item.shortcut && <kbd>{item.shortcut}</kbd>}</button>)}</div>}</div>)}</div>
    <div className="rich-editor-toolbar" role="toolbar" aria-label="Formatação do documento">
      <select aria-label="Estilo do parágrafo" defaultValue="p" onChange={(event) => execute('formatBlock', event.target.value)}><option value="p">Parágrafo</option><option value="h1">Título 1</option><option value="h2">Título 2</option><option value="h3">Título 3</option><option value="blockquote">Citação</option></select>
      {commands.map((item) => <button key={item.title} type="button" className="toolbar-tool" title={item.title} aria-label={item.title} data-tooltip={item.title} onMouseDown={(event) => event.preventDefault()} onClick={() => execute(item.command, item.value)}><ToolbarIcon name={item.command} /></button>)}
      <button className="toolbar-tool" type="button" title="Inserir link" aria-label="Inserir link" data-tooltip="Inserir link" onMouseDown={(event) => { event.preventDefault(); saveSelection(); }} onClick={insertLink}><ToolbarIcon name="link" /></button>
      <button className="toolbar-tool" type="button" title="Inserir imagem" aria-label="Inserir imagem" data-tooltip="Inserir imagem" onMouseDown={(event) => { event.preventDefault(); saveSelection(); }} onClick={() => imageInputRef.current?.click()}><ToolbarIcon name="image" /></button>
      <button className="toolbar-tool" type="button" title="Inserir tabela" aria-label="Inserir tabela" data-tooltip="Inserir tabela" onMouseDown={(event) => event.preventDefault()} onClick={() => { setTableContext(null); setOpenMenu('Tabela'); setTableGridOpen(true); }}><ToolbarIcon name="table" /></button>
      <button className="toolbar-tool" type="button" title="Limpar formatação" aria-label="Limpar formatação" data-tooltip="Limpar formatação" onMouseDown={(event) => event.preventDefault()} onClick={() => execute('removeFormat')}><ToolbarIcon name="clear" /></button>
      <input ref={imageInputRef} className="sr-only" type="file" accept="image/png,image/jpeg" onChange={(event) => { insertImage(event.target.files?.[0]); event.currentTarget.value = ''; }} />
    </div>
    {sourceMode ? <textarea className="rich-editor-source" aria-label="Código-fonte HTML do documento" value={value} onChange={(event) => onChange(event.target.value)} /> : <div ref={editorRef} className="rich-editor-content" contentEditable suppressContentEditableWarning role="textbox" aria-multiline="true" aria-label="Conteúdo do documento" onInput={(event) => { applyInlineStyles(event.currentTarget); onChange(event.currentTarget.innerHTML); saveSelection(); }} onKeyUp={saveSelection} onMouseUp={saveSelection} onBlur={saveSelection} onClick={() => { setTableContext(null); activeTableCellRef.current = null; }} onContextMenu={(event) => { const cell = (event.target as Element).closest('td,th') as HTMLTableCellElement | null; if (!cell) return; event.preventDefault(); saveSelection(); activeTableCellRef.current = cell; const root = rootRef.current?.getBoundingClientRect(); if (root) setTableContext({ x: Math.min(event.clientX - root.left, root.width - 210), y: event.clientY - root.top + 8 }); }} />}
    {tableContext && <div className="table-context-menu" style={{ left: Math.max(8, tableContext.x), top: tableContext.y }} role="menu" aria-label="Editar tabela"><strong>Editar tabela</strong><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('rowAbove')}>Adicionar linha acima</button><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('rowBelow')}>Adicionar linha abaixo</button><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('columnLeft')}>Adicionar coluna à esquerda</button><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('columnRight')}>Adicionar coluna à direita</button><hr /><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('deleteRow')}>Excluir linha</button><button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('deleteColumn')}>Excluir coluna</button><button type="button" className="danger" onMouseDown={(event) => event.preventDefault()} onClick={() => tableAction('deleteTable')}>Excluir tabela</button></div>}
  </div>;
}
