import { describe, expect, it } from 'vitest';
import { applyInlineStyles, parseAllowedStyles } from './inline-styles';

describe('estilos do conteúdo documental', () => {
  it('aceita somente as propriedades permitidas pelo sanitizador', () => {
    expect(parseAllowedStyles('text-align: center; background-color: rgb(255, 255, 0); line-height: 1.5; position: fixed; background-image: url(x)')).toEqual([
      ['text-align', 'center'], ['background-color', 'rgb(255, 255, 0)'], ['line-height', '1.5'],
    ]);
  });

  it('reaplica alinhamento, cor de fundo e altura da linha pelo CSSOM', () => {
    const root = document.createElement('div');
    root.innerHTML = '<p style="text-align: justify; line-height: 2">Texto</p><span style="background-color: #ffff00; position: absolute">Destaque</span>';
    applyInlineStyles(root);
    const paragraph = root.querySelector('p') as HTMLElement;
    const span = root.querySelector('span') as HTMLElement;
    expect(paragraph.style.textAlign).toBe('justify');
    expect(paragraph.style.lineHeight).toBe('2');
    expect(span.style.backgroundColor).not.toBe('');
  });
});
