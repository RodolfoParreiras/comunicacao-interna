import { describe, expect, it } from 'vitest';
import { formatCnpj, formatCpf, formatPhone, formatPostalCode } from './input-masks';

describe('máscaras dos documentos e contatos', () => {
  it('formata CPF e limita a onze dígitos', () => {
    expect(formatCpf('52998224725')).toBe('529.982.247-25');
    expect(formatCpf('529.982.247-25123')).toBe('529.982.247-25');
  });

  it('formata CNPJ e CEP', () => {
    expect(formatCnpj('11222333000181')).toBe('11.222.333/0001-81');
    expect(formatPostalCode('25850000')).toBe('25850-000');
  });

  it('formata telefone fixo e celular', () => {
    expect(formatPhone('2434567890')).toBe('(24) 3456-7890');
    expect(formatPhone('24987654321')).toBe('(24) 98765-4321');
  });

  it('aceita digitação progressiva e remove caracteres inválidos', () => {
    expect(formatCpf('5299')).toBe('529.9');
    expect(formatCnpj('11.a22')).toBe('11.22');
    expect(formatPostalCode('25850-')).toBe('25850');
    expect(formatPhone('(24) 9')).toBe('(24) 9');
  });
});
