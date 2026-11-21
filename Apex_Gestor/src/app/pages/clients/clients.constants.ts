import { AuthService } from '../../core/auth.service';
import { ApexRole } from '../../core/models';

export const CLIENT_VIEW_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_SUPERVISOR',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR'
];

export const CLIENT_WRITE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_SUPERVISOR'
];

export const CLIENT_DISABLE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];

export type ClientStatusFilter = 'all' | 'active' | 'inactive';

export interface ClientsListState {
  q: string;
  status: ClientStatusFilter;
  uf: string;
  sortKey: string;
  sortDir: 'asc' | 'desc';
  page: number;
  pageSize: number;
}

export const DEFAULT_CLIENTS_LIST_STATE: ClientsListState = {
  q: '',
  status: 'all',
  uf: '',
  sortKey: 'nomeRazao',
  sortDir: 'asc',
  page: 1,
  pageSize: 20
};

export function isMaskedPiiValue(value: unknown): boolean {
  if (typeof value !== 'string') {
    return false;
  }
  const trimmed = value.trim();
  return trimmed.includes('***') || trimmed.includes('(**)');
}

export function onlyDigits(value: string): string {
  return value.replace(/\D/g, '');
}

export function formatDocumentDisplay(value?: string): string {
  if (!value) {
    return '-';
  }
  if (isMaskedPiiValue(value)) {
    return value;
  }
  const digits = onlyDigits(value);
  if (digits.length === 11) {
    return digits.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4');
  }
  if (digits.length === 14) {
    return digits.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/, '$1.$2.$3/$4-$5');
  }
  return value;
}

export function resolveClientUserScope(auth: AuthService | null | undefined): string | number | undefined {
  const user = auth && typeof auth.user === 'function' ? auth.user() : null;
  return user?.usuarioId ?? user?.login;
}

export function clientsListStorageKey(userKey: string | number | undefined): string {
  const scope = userKey !== undefined && userKey !== null && String(userKey).trim() !== ''
    ? String(userKey)
    : 'anon';
  return `apex.list.state.clients.${scope}`;
}

export function saveClientsListState(
  state: ClientsListState,
  userKey: string | number | undefined
): void {
  try {
    sessionStorage.setItem(clientsListStorageKey(userKey), JSON.stringify(state));
  } catch {
    // Armazenamento indisponivel em contexto restrito; segue sem persistir filtros.
  }
}

export function loadClientsListState(
  userKey: string | number | undefined
): Partial<ClientsListState> | null {
  try {
    const raw = sessionStorage.getItem(clientsListStorageKey(userKey));
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw) as Partial<ClientsListState>;
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch {
    return null;
  }
}

export function clientsStateToQueryParams(state: ClientsListState): Record<string, string> {
  const params: Record<string, string> = {};
  if (state.q.trim()) {
    params['q'] = state.q.trim();
  }
  if (state.status !== DEFAULT_CLIENTS_LIST_STATE.status) {
    params['status'] = state.status;
  }
  if (state.uf.trim()) {
    params['uf'] = state.uf.trim().toUpperCase();
  }
  if (state.sortKey !== DEFAULT_CLIENTS_LIST_STATE.sortKey) {
    params['sort'] = state.sortKey;
  }
  if (state.sortDir !== DEFAULT_CLIENTS_LIST_STATE.sortDir) {
    params['dir'] = state.sortDir;
  }
  if (state.page > 1) {
    params['page'] = String(state.page);
  }
  if (state.pageSize !== DEFAULT_CLIENTS_LIST_STATE.pageSize) {
    params['size'] = String(state.pageSize);
  }
  return params;
}

export function readClientsReturnQueryParams(
  userKey: string | number | undefined,
  options: { resetPage?: boolean } = {}
): Record<string, string> {
  const stored = loadClientsListState(userKey);
  if (!stored) {
    return {};
  }
  const merged: ClientsListState = {
    q: typeof stored.q === 'string' ? stored.q : DEFAULT_CLIENTS_LIST_STATE.q,
    status: stored.status === 'active' || stored.status === 'inactive' ? stored.status : 'all',
    uf: typeof stored.uf === 'string' ? stored.uf : '',
    sortKey: typeof stored.sortKey === 'string' && stored.sortKey ? stored.sortKey : DEFAULT_CLIENTS_LIST_STATE.sortKey,
    sortDir: stored.sortDir === 'desc' ? 'desc' : 'asc',
    page: options.resetPage ? 1 : (typeof stored.page === 'number' && stored.page > 0 ? stored.page : 1),
    pageSize: typeof stored.pageSize === 'number' && stored.pageSize > 0 ? stored.pageSize : DEFAULT_CLIENTS_LIST_STATE.pageSize
  };
  return clientsStateToQueryParams(merged);
}
