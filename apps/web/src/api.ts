// Cliente HTTP único da aplicação. Toda chamada à API passa por aqui para garantir:
// - no máximo MAX_SIMULTANEAS requisições em andamento (as demais aguardam em fila);
// - leituras idênticas em andamento compartilham a mesma requisição;
// - dados de referência podem ficar em cache por alguns segundos e são invalidados após alterações;
// - a mesma alteração não é enviada duas vezes enquanto a primeira não termina (clique duplo).

export const apiBase = import.meta.env.VITE_API_URL ?? '/api';

const MAX_SIMULTANEAS = 2;
const MENSAGEM_INDISPONIVEL = 'O serviço está indisponível. Tente novamente em instantes.';

export class ApiError extends Error {
  readonly status: number;
  readonly code: string | undefined;
  constructor(status: number, message: string, code?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

export function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

export function errorText(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback;
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH';
export interface RequestOptions {
  method?: Method;
  /** Objeto enviado como JSON, ou arquivo enviado como corpo binário. */
  body?: unknown;
  headers?: Record<string, string>;
  signal?: AbortSignal;
  /** Somente GET: mantém a resposta em memória por este tempo (ms). */
  cacheMs?: number;
  /** Prefixos de caminho cujo cache deve ser descartado após uma alteração bem-sucedida. */
  invalidates?: string[];
}

// ---------------------------------------------------------------- fila de concorrência

let emAndamento = 0;
const fila: Array<() => void> = [];

function liberar() {
  emAndamento -= 1;
  fila.shift()?.();
}

function aguardarVez(signal?: AbortSignal): Promise<void> {
  if (emAndamento < MAX_SIMULTANEAS) { emAndamento += 1; return Promise.resolve(); }
  return new Promise((resolve, reject) => {
    const entrar = () => { signal?.removeEventListener('abort', cancelar); emAndamento += 1; resolve(); };
    const cancelar = () => { const indice = fila.indexOf(entrar); if (indice >= 0) fila.splice(indice, 1); reject(new DOMException('Requisição cancelada.', 'AbortError')); };
    fila.push(entrar);
    signal?.addEventListener('abort', cancelar, { once: true });
  });
}

// ---------------------------------------------------------------- cache e deduplicação

const cache = new Map<string, { expira: number; valor: unknown }>();
const compartilhadas = new Map<string, Promise<unknown>>();

export function invalidate(...prefixos: string[]) {
  for (const chave of [...cache.keys()]) if (prefixos.some((prefixo) => chave.startsWith(prefixo))) cache.delete(chave);
}

/** Descarta todo o cache (troca de setor, saída do sistema). */
export function clearApiCache() {
  cache.clear();
}

// ---------------------------------------------------------------- sessão expirada

const SESSAO_EXPIRADA = 'pmps:sessao-expirada';
const TERMO_PENDENTE = 'pmps:termo-pendente';
const SESSAO_ATUALIZAR = 'pmps:sessao-atualizar';
export function onConsentRequired(callback: () => void): () => void {
  window.addEventListener(TERMO_PENDENTE, callback);
  return () => window.removeEventListener(TERMO_PENDENTE, callback);
}
/** Pede à aplicação que recarregue a sessão (ex.: o administrador alterou as próprias permissões no setor ativo). */
export function requestSessionRefresh(): void { window.dispatchEvent(new Event(SESSAO_ATUALIZAR)); }
export function onSessionRefresh(callback: () => void): () => void {
  window.addEventListener(SESSAO_ATUALIZAR, callback);
  return () => window.removeEventListener(SESSAO_ATUALIZAR, callback);
}
export function onSessionExpired(callback: () => void): () => void {
  window.addEventListener(SESSAO_EXPIRADA, callback);
  return () => window.removeEventListener(SESSAO_EXPIRADA, callback);
}

// ---------------------------------------------------------------- requisição

async function executar<T>(path: string, options: RequestOptions): Promise<T> {
  const method = options.method ?? 'GET';
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
  let body: BodyInit | undefined;
  if (options.body instanceof Blob) {
    body = options.body;
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }
  await aguardarVez(options.signal);
  let response: Response;
  try {
    response = await fetch(`${apiBase}${path}`, { method, credentials: 'include', headers, ...(body === undefined ? {} : { body }), ...(options.signal ? { signal: options.signal } : {}) });
  } catch (error) {
    if (isAbort(error)) throw error;
    throw new ApiError(0, MENSAGEM_INDISPONIVEL);
  } finally {
    liberar();
  }
  if (!response.ok) {
    const corpo = await response.json().catch(() => ({})) as { error?: string; code?: string };
    // 401 fora das rotas de autenticação significa sessão encerrada ou expirada — exceto a senha de confirmação
    // incorreta (assinar, cancelar), em que a sessão continua válida.
    if (response.status === 401 && !path.startsWith('/v1/auth/') && corpo.code !== 'REAUTHENTICATION_FAILED') window.dispatchEvent(new Event(SESSAO_EXPIRADA));
    // Nova versão do termo de consentimento publicada durante a sessão: a aplicação recarrega a sessão e pede o aceite.
    if (response.status === 403 && corpo.code === 'CONSENT_REQUIRED') window.dispatchEvent(new Event(TERMO_PENDENTE));
    throw new ApiError(response.status, corpo.error ?? 'Não foi possível concluir a operação.', corpo.code);
  }
  if (response.status === 204) return undefined as T;
  const tipo = response.headers.get('Content-Type') ?? '';
  return (tipo.includes('application/json') ? await response.json() : undefined) as T;
}

export function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET';
  if (method === 'GET') {
    const guardado = cache.get(path);
    if (guardado && guardado.expira > Date.now()) return Promise.resolve(guardado.valor as T);
    // Leituras canceláveis (listagens com filtros) não são compartilhadas para que o cancelamento não afete outro chamador.
    if (options.signal) return executar<T>(path, options).then((valor) => guardar(path, valor, options));
  }
  const chave = `${method} ${path}`;
  const existente = compartilhadas.get(chave);
  if (existente) return existente as Promise<T>;
  const promessa = executar<T>(path, options)
    .then((valor) => {
      if (method === 'GET') guardar(path, valor, options);
      else if (options.invalidates?.length) invalidate(...options.invalidates);
      return valor;
    })
    .finally(() => compartilhadas.delete(chave));
  compartilhadas.set(chave, promessa);
  return promessa;
}

function guardar<T>(path: string, valor: T, options: RequestOptions): T {
  if (options.cacheMs) cache.set(path, { expira: Date.now() + options.cacheMs, valor });
  return valor;
}

// ---------------------------------------------------------------- avisos de alteração entre telas

export type DataArea = 'documents' | 'organization' | 'branding';
const ALTERACAO = 'pmps:dados-alterados';

/** Avisa as telas interessadas (ex.: contadores do menu) de que dados de uma área mudaram. */
export function notifyChange(area: DataArea) {
  window.dispatchEvent(new CustomEvent<DataArea>(ALTERACAO, { detail: area }));
}

export function onChange(area: DataArea, callback: () => void): () => void {
  const ouvir = (event: Event) => { if ((event as CustomEvent<DataArea>).detail === area) callback(); };
  window.addEventListener(ALTERACAO, ouvir);
  return () => window.removeEventListener(ALTERACAO, ouvir);
}
