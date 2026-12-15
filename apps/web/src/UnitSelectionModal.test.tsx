import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { UnitSelectionModal, type SelectableUnit } from './UnitSelectionModal';

const units: SelectableUnit[] = [
  { id: 'u1', name: 'Manutenção', secretariatName: 'Secretaria de Tecnologia', isDefault: false },
  { id: 'u2', name: 'Setor de Homologação', secretariatName: 'Secretaria de Testes', isDefault: true },
  { id: 'u3', name: 'Administrativo', secretariatName: 'Secretaria de Tecnologia', isDefault: false },
  { id: 'u4', name: 'Protocolo', secretariatName: 'Secretaria de Administração', isDefault: false },
  { id: 'u5', name: 'Contabilidade', secretariatName: 'Secretaria de Fazenda', isDefault: false },
  { id: 'u6', name: 'Tesouraria', secretariatName: 'Secretaria de Fazenda', isDefault: false },
  { id: 'u7', name: 'Ouvidoria', secretariatName: 'Gabinete do Prefeito', isDefault: false },
];

function optionNames() {
  return within(screen.getByRole('listbox', { name: /setores autorizados/i })).getAllByRole('option').map((option) => option.querySelector('strong')?.textContent);
}

describe('UnitSelectionModal', () => {
  afterEach(cleanup);

  it('ordena por secretaria e pagina de 5 em 5 setores, abrindo na página do setor atual', () => {
    const onSelect = vi.fn();
    render(<UnitSelectionModal units={units} currentUnitId="u2" switchingUnitId={null} onSelect={onSelect} onClose={vi.fn()} />);
    expect(screen.getByText('Página 2 de 2')).toBeInTheDocument();
    expect(optionNames()).toEqual(['Manutenção', 'Setor de Homologação']);
    fireEvent.click(screen.getByRole('button', { name: 'Anterior' }));
    expect(optionNames()).toEqual(['Ouvidoria', 'Protocolo', 'Contabilidade', 'Tesouraria', 'Administrativo']);
    expect(screen.getByText('Mostrando 1 a 5 de 7 setores')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('option', { name: /protocolo/i }));
    expect(onSelect).toHaveBeenCalledWith('u4');
  });

  it('não mostra paginação com até 5 setores', () => {
    render(<UnitSelectionModal units={units.slice(0, 3)} currentUnitId="u2" switchingUnitId={null} onSelect={vi.fn()} onClose={vi.fn()} />);
    expect(optionNames()).toEqual(['Administrativo', 'Manutenção', 'Setor de Homologação']);
    expect(screen.queryByRole('navigation', { name: /páginas de setores/i })).not.toBeInTheDocument();
  });
});
