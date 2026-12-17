// A política de segurança (CSP `style-src 'self'`) impede o navegador de aplicar atributos `style`
// vindos do HTML do documento. Os estilos permitidos — os mesmos aceitos pelo sanitizador da API —
// são reaplicados pelo CSSOM, que a política permite, sem liberar estilos inline arbitrários.
const allowedStyles: Record<string, RegExp> = {
  'text-align': /^(left|right|center|justify)$/,
  'font-weight': /^(normal|bold|[1-9]00)$/,
  'font-style': /^(normal|italic)$/,
  'text-decoration': /^(none|underline|line-through)$/,
  'text-decoration-line': /^(none|underline|line-through)$/,
  'font-family': /^[a-zA-Z0-9 ,'"-]{1,80}$/,
  'font-size': /^(?:[1-9]|[1-9][0-9])(?:px|pt|em|rem|%)$/,
  'color': /^(#[0-9a-fA-F]{3,8}|rgba?\(\s*\d{1,3}\s*,\s*\d{1,3}\s*,\s*\d{1,3}\s*(,\s*(0|1|0?\.\d+)\s*)?\))$/,
  'background-color': /^(#[0-9a-fA-F]{3,8}|rgba?\(\s*\d{1,3}\s*,\s*\d{1,3}\s*,\s*\d{1,3}\s*(,\s*(0|1|0?\.\d+)\s*)?\))$/,
  'line-height': /^(?:1|2|3)(?:\.\d)?$/,
  'margin-left': /^(2|4|6|8|10|12|14|16|18|20)em$/,
};

export function parseAllowedStyles(styleText: string): Array<[string, string]> {
  const declarations: Array<[string, string]> = [];
  for (const declaration of styleText.split(';')) {
    const separator = declaration.indexOf(':');
    if (separator < 0) continue;
    const property = declaration.slice(0, separator).trim().toLowerCase();
    const value = declaration.slice(separator + 1).trim();
    const pattern = allowedStyles[property];
    if (pattern?.test(value)) declarations.push([property, value]);
  }
  return declarations;
}

export function applyInlineStyles(root: HTMLElement | null) {
  if (!root) return;
  for (const element of root.querySelectorAll<HTMLElement>('[style]')) {
    const styleText = element.getAttribute('style') ?? '';
    for (const [property, value] of parseAllowedStyles(styleText)) {
      if (element.style.getPropertyValue(property) !== value) element.style.setProperty(property, value);
    }
  }
}
