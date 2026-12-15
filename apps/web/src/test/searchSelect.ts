import { fireEvent, screen, within } from '@testing-library/react';

/** Digita no SearchSelect e escolhe a opção cujo texto contém `texto`. */
export function chooseOption(campo: HTMLElement, texto: string, busca = texto) {
  fireEvent.focus(campo);
  fireEvent.change(campo, { target: { value: busca } });
  const opcao = within(screen.getByRole('listbox')).getAllByRole('option').find((item) => item.textContent?.includes(texto));
  if (!opcao) throw new Error(`Opção não encontrada: ${texto}`);
  fireEvent.mouseDown(opcao);
}
