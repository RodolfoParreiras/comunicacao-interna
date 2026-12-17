// Navegação sem rotas na URL: o endereço do navegador permanece fixo e a tela atual fica guardada no estado
// do histórico (history.state). Assim, voltar/avançar e recarregar (F5) continuam funcionando, mas não é possível
// abrir telas, caixas ou documentos digitando ou alterando o endereço. A única rota pública preservada é o
// validador de autenticidade (#validar/CÓDIGO), usado pelos QR Codes dos documentos já emitidos.

export type View = 'home' | 'settings' | 'documents' | 'newDocument' | 'reports' | 'audit';
export type Box = 'inbox' | 'sent' | 'drafts' | 'signatures' | 'cancelled' | 'all';
export type QuickFilter = 'unread' | 'awaitingAcknowledgement' | 'dueSoon' | 'overdue';
export type Module = 'general' | 'secretariats' | 'units' | 'users' | 'documentTypes' | 'consentTerms';

export interface NavigationState {
  view: View;
  box: Box;
  quickFilter?: QuickFilter | undefined;
  documentId?: string | undefined;
  editingDocumentId?: string | undefined;
  module: Module;
}

const MARCA = 'pmps.navegacao';
const views: readonly View[] = ['home', 'settings', 'documents', 'newDocument', 'reports', 'audit'];
const boxes: readonly Box[] = ['inbox', 'sent', 'drafts', 'signatures', 'cancelled', 'all'];
const filters: readonly QuickFilter[] = ['unread', 'awaitingAcknowledgement', 'dueSoon', 'overdue'];
const modules: readonly Module[] = ['general', 'secretariats', 'units', 'users', 'documentTypes', 'consentTerms'];
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export const initialNavigation: NavigationState = { view: 'home', box: 'inbox', module: 'general' };

/** Endereço fixo da aplicação: caminho atual, sem consulta nem fragmento. */
function fixedAddress() {
  return window.location.pathname || '/';
}

/** Lê e valida o estado guardado no histórico; qualquer valor inesperado volta ao Início. */
export function readNavigation(state: unknown = window.history.state): NavigationState {
  if (!state || typeof state !== 'object' || !(MARCA in state)) return initialNavigation;
  const value = (state as Record<string, unknown>)[MARCA];
  if (!value || typeof value !== 'object') return initialNavigation;
  const item = value as Record<string, unknown>;
  const pick = <T extends string>(candidate: unknown, allowed: readonly T[]) => (allowed as readonly unknown[]).includes(candidate) ? candidate as T : undefined;
  const id = (candidate: unknown) => typeof candidate === 'string' && uuid.test(candidate) ? candidate : undefined;
  const quickFilter = pick(item.quickFilter, filters); const documentId = id(item.documentId); const editingDocumentId = id(item.editingDocumentId);
  return {
    view: pick(item.view, views) ?? 'home',
    box: pick(item.box, boxes) ?? 'inbox',
    module: pick(item.module, modules) ?? 'general',
    ...(quickFilter ? { quickFilter } : {}),
    ...(documentId ? { documentId } : {}),
    ...(editingDocumentId ? { editingDocumentId } : {}),
  };
}

/** Registra a tela no histórico mantendo o endereço fixo. */
export function saveNavigation(state: NavigationState, replace = false) {
  const entry = { [MARCA]: state };
  window.history[replace ? 'replaceState' : 'pushState'](entry, '', fixedAddress());
}

/** Remove rotas antigas (#documentos/..., #configuracoes/...) do endereço ao abrir a aplicação. */
export function clearLegacyAddress() {
  if (window.location.hash || window.location.search) window.history.replaceState(window.history.state, '', fixedAddress());
}

/** Código do validador público, única rota aceita na URL. */
export function validationCodeFromAddress(): string | undefined {
  return window.location.hash.match(/^#validar\/([A-Fa-f0-9]{16})$/)?.[1]?.toUpperCase();
}
