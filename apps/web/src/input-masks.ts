function digits(value: string, maximumLength: number): string {
  return value.replace(/\D/g, '').slice(0, maximumLength);
}

export function formatCpf(value: string): string {
  const normalized = digits(value, 11);
  if (normalized.length <= 3) return normalized;
  if (normalized.length <= 6) return `${normalized.slice(0, 3)}.${normalized.slice(3)}`;
  if (normalized.length <= 9) return `${normalized.slice(0, 3)}.${normalized.slice(3, 6)}.${normalized.slice(6)}`;
  return `${normalized.slice(0, 3)}.${normalized.slice(3, 6)}.${normalized.slice(6, 9)}-${normalized.slice(9)}`;
}

export function formatCnpj(value: string): string {
  const normalized = digits(value, 14);
  if (normalized.length <= 2) return normalized;
  if (normalized.length <= 5) return `${normalized.slice(0, 2)}.${normalized.slice(2)}`;
  if (normalized.length <= 8) return `${normalized.slice(0, 2)}.${normalized.slice(2, 5)}.${normalized.slice(5)}`;
  if (normalized.length <= 12) return `${normalized.slice(0, 2)}.${normalized.slice(2, 5)}.${normalized.slice(5, 8)}/${normalized.slice(8)}`;
  return `${normalized.slice(0, 2)}.${normalized.slice(2, 5)}.${normalized.slice(5, 8)}/${normalized.slice(8, 12)}-${normalized.slice(12)}`;
}

export function formatPostalCode(value: string): string {
  const normalized = digits(value, 8);
  if (normalized.length <= 5) return normalized;
  return `${normalized.slice(0, 5)}-${normalized.slice(5)}`;
}

export function formatPhone(value: string): string {
  const normalized = digits(value, 11);
  if (!normalized) return '';
  if (normalized.length < 3) return `(${normalized}`;

  const areaCode = normalized.slice(0, 2);
  const subscriber = normalized.slice(2);
  const firstPartLength = normalized.length === 11 ? 5 : 4;
  if (subscriber.length <= firstPartLength) return `(${areaCode}) ${subscriber}`;
  return `(${areaCode}) ${subscriber.slice(0, firstPartLength)}-${subscriber.slice(firstPartLength)}`;
}
