import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { RichTextEditor } from './RichTextEditor';

function placeCaret(node: Node) {
  const range = document.createRange();
  range.selectNodeContents(node);
  range.collapse(true);
  const selection = window.getSelection();
  selection?.removeAllRanges();
  selection?.addRange(range);
}

describe('RichTextEditor', () => {
  afterEach(cleanup);

  it('aumenta e diminui o recuo do parágrafo com Tab e Shift+Tab', () => {
    const onChange = vi.fn();
    render(<RichTextEditor value="<p>Primeiro</p><p>Segundo</p>" onChange={onChange} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    const segundo = editor.querySelectorAll('p')[1];
    if (!segundo?.firstChild) throw new Error('Parágrafo não encontrado.');
    placeCaret(segundo.firstChild);

    expect(fireEvent.keyDown(editor, { key: 'Tab' })).toBe(false);
    fireEvent.keyDown(editor, { key: 'Tab' });
    expect(onChange).toHaveBeenLastCalledWith('<p>Primeiro</p><p style="margin-left: 4em;">Segundo</p>');

    fireEvent.keyDown(editor, { key: 'Tab', shiftKey: true });
    fireEvent.keyDown(editor, { key: 'Tab', shiftKey: true });
    fireEvent.keyDown(editor, { key: 'Tab', shiftKey: true });
    expect(onChange).toHaveBeenLastCalledWith('<p>Primeiro</p><p>Segundo</p>');
  });

  it('não leva o recuo para o parágrafo criado com Enter', () => {
    const onChange = vi.fn();
    render(<RichTextEditor value={'<p style="margin-left: 2em;">Recuado</p><p style="margin-left: 2em;">Novo</p>'} onChange={onChange} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    const novo = editor.querySelectorAll('p')[1];
    if (!novo?.firstChild) throw new Error('Parágrafo não encontrado.');
    placeCaret(novo.firstChild);

    editor.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertParagraph' }));
    expect(onChange).toHaveBeenLastCalledWith('<p style="margin-left: 2em;">Recuado</p><p>Novo</p>');
  });

  it('diminui o recuo com Backspace somente no início do parágrafo', () => {
    const onChange = vi.fn();
    render(<RichTextEditor value={'<p style="margin-left: 4em;">Texto</p>'} onChange={onChange} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    const texto = editor.querySelector('p')?.firstChild;
    if (!texto) throw new Error('Parágrafo não encontrado.');

    const meio = document.createRange(); meio.setStart(texto, 2); meio.collapse(true);
    window.getSelection()?.removeAllRanges(); window.getSelection()?.addRange(meio);
    expect(fireEvent.keyDown(editor, { key: 'Backspace' })).toBe(true);
    expect(onChange).not.toHaveBeenCalled();

    placeCaret(texto);
    expect(fireEvent.keyDown(editor, { key: 'Backspace' })).toBe(false);
    expect(onChange).toHaveBeenLastCalledWith('<p style="margin-left: 2em;">Texto</p>');
    fireEvent.keyDown(editor, { key: 'Backspace' });
    expect(onChange).toHaveBeenLastCalledWith('<p>Texto</p>');
    expect(fireEvent.keyDown(editor, { key: 'Backspace' })).toBe(true);
  });

  it('aplica recuo pelos botões da barra de ferramentas', () => {
    const onChange = vi.fn();
    render(<RichTextEditor value="<p>Texto</p>" onChange={onChange} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    const paragrafo = editor.querySelector('p');
    if (!paragrafo?.firstChild) throw new Error('Parágrafo não encontrado.');
    placeCaret(paragrafo.firstChild);
    fireEvent.mouseUp(editor);

    fireEvent.click(screen.getByRole('button', { name: 'Aumentar recuo' }));
    expect(onChange).toHaveBeenLastCalledWith('<p style="margin-left: 2em;">Texto</p>');
    fireEvent.click(screen.getByRole('button', { name: 'Diminuir recuo' }));
    expect(onChange).toHaveBeenLastCalledWith('<p>Texto</p>');
  });

  it('navega entre as células da tabela com Tab sem criar recuo', () => {
    const onChange = vi.fn();
    render(<RichTextEditor value="<table><tbody><tr><td>A</td><td>B</td></tr></tbody></table>" onChange={onChange} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    const [primeira, segunda] = Array.from(editor.querySelectorAll('td'));
    if (!primeira?.firstChild || !segunda) throw new Error('Células não encontradas.');
    placeCaret(primeira.firstChild);

    fireEvent.keyDown(editor, { key: 'Tab' });
    expect(segunda.contains(window.getSelection()?.anchorNode ?? null)).toBe(true);
    expect(onChange).not.toHaveBeenCalled();
  });

  it('deixa o Tab sair do editor depois de Esc', () => {
    render(<RichTextEditor value="<p>Texto</p>" onChange={vi.fn()} />);
    const editor = screen.getByRole('textbox', { name: 'Conteúdo do documento' });
    fireEvent.keyDown(editor, { key: 'Escape' });
    expect(fireEvent.keyDown(editor, { key: 'Tab' })).toBe(true);
  });
});
