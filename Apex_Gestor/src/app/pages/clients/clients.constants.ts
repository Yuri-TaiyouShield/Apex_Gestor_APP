import { AuthService } from '../../core/auth.service';
import {
  CrudListDefaults,
  CrudListState,
  crudStateToQueryParams,
  loadCrudListState,
  readCrudReturnQueryParams,
  resolveAuthUserScope,
  saveCrudListState
} from '../../core/crud-list-state';
import {
  formatDocumentDisplay,
  isMaskedPiiValue,
  onlyDigits
} from '../../core/form-validators';
import { ApexRole } from '../../core/models';

export { formatDocumentDisplay, isMaskedPiiValue, onlyDigits };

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

const CLIENTS_DEFAULTS: CrudListDefaults = {
  status: DEFAULT_CLIENTS_LIST_STATE.status,
  sortKey: DEFAULT_CLIENTS_LIST_STATE.sortKey,
  sortDir: DEFAULT_CLIENTS_LIST_STATE.sortDir,
  pageSize: DEFAULT_CLIENTS_LIST_STATE.pageSize,
  extraKeys: ['uf']
};

export function resolveClientUserScope(auth: AuthService | null | undefined): string | number | undefined {
  return resolveAuthUserScope(auth);
}

export function saveClientsListState(
  state: ClientsListState,
  userKey: string | number | undefined
): void {
  saveCrudListState('clients', toGenericState(state), userKey);
}

export function loadClientsListState(
  userKey: string | number | undefined
): Partial<ClientsListState> | null {
  const loaded = loadCrudListState('clients', userKey);
  if (!loaded) {
    return null;
  }
  return {
    q: loaded.q,
    status: loaded.status === 'active' || loaded.status === 'inactive' ? loaded.status : 'all',
    uf: loaded.extra?.['uf'] ?? '',
    sortKey: loaded.sortKey,
    sortDir: loaded.sortDir,
    page: loaded.page,
    pageSize: loaded.pageSize
  };
}

export function clientsStateToQueryParams(state: ClientsListState): Record<string, string> {
  return crudStateToQueryParams(toGenericState(state), CLIENTS_DEFAULTS);
}

export function readClientsReturnQueryParams(
  userKey: string | number | undefined,
  options: { resetPage?: boolean } = {}
): Record<string, string> {
  return readCrudReturnQueryParams('clients', userKey, CLIENTS_DEFAULTS, options);
}

function toGenericState(state: ClientsListState): CrudListState {
  return {
    q: state.q,
    status: state.status,
    extra: state.uf.trim() ? { uf: state.uf.trim().toUpperCase() } : {},
    sortKey: state.sortKey,
    sortDir: state.sortDir,
    page: state.page,
    pageSize: state.pageSize
  };
}
