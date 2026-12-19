import { AuthService } from './auth.service';

export type CrudStatusFilter = 'all' | 'active' | 'inactive';

export interface CrudListState {
  q: string;
  status: string;
  extra: Record<string, string>;
  sortKey: string;
  sortDir: 'asc' | 'desc';
  page: number;
  pageSize: number;
}

export interface CrudListDefaults {
  status: string;
  sortKey: string;
  sortDir: 'asc' | 'desc';
  pageSize: number;
  extraKeys?: string[];
  allowedStatuses?: readonly string[];
}

export function resolveAuthUserScope(auth: AuthService | null | undefined): string | number | undefined {
  const user = auth && typeof auth.user === 'function' ? auth.user() : null;
  return user?.usuarioId ?? user?.login;
}

export function crudListStorageKey(
  entityKey: string,
  userKey: string | number | undefined
): string {
  const scope = userKey !== undefined && userKey !== null && String(userKey).trim() !== ''
    ? String(userKey)
    : 'anon';
  return `apex.list.state.${entityKey}.${scope}`;
}

export function saveCrudListState(
  entityKey: string,
  state: CrudListState,
  userKey: string | number | undefined
): void {
  try {
    sessionStorage.setItem(crudListStorageKey(entityKey, userKey), JSON.stringify(state));
  } catch {
    // Armazenamento indisponivel em contexto restrito; segue sem persistir filtros.
  }
}

export function loadCrudListState(
  entityKey: string,
  userKey: string | number | undefined
): Partial<CrudListState> | null {
  try {
    const raw = sessionStorage.getItem(crudListStorageKey(entityKey, userKey));
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw) as Partial<CrudListState>;
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch {
    return null;
  }
}

export function crudStateToQueryParams(
  state: CrudListState,
  defaults: CrudListDefaults
): Record<string, string> {
  const params: Record<string, string> = {};
  if (state.q.trim()) {
    params['q'] = state.q.trim();
  }
  if (state.status !== defaults.status) {
    params['status'] = state.status;
  }
  for (const extraKey of defaults.extraKeys ?? Object.keys(state.extra)) {
    const rawVal = (state.extra[extraKey] ?? '').trim();
    if (rawVal) {
      params[extraKey] = rawVal;
    }
  }
  if (state.sortKey !== defaults.sortKey) {
    params['sort'] = state.sortKey;
  }
  if (state.sortDir !== defaults.sortDir) {
    params['dir'] = state.sortDir;
  }
  if (state.page > 1) {
    params['page'] = String(state.page);
  }
  if (state.pageSize !== defaults.pageSize) {
    params['size'] = String(state.pageSize);
  }
  return params;
}

export function parseCrudQueryParams(
  query: Record<string, unknown>,
  defaults: CrudListDefaults
): CrudListState {
  const allowed = defaults.allowedStatuses ?? ['all', 'active', 'inactive'];
  const rawStatus = typeof query['status'] === 'string' ? query['status'] : '';
  const status = allowed.includes(rawStatus) ? rawStatus : defaults.status;

  const extra: Record<string, string> = {};
  for (const extraKey of defaults.extraKeys ?? []) {
    const raw = query[extraKey];
    extra[extraKey] = typeof raw === 'string' ? raw.trim() : '';
  }

  const parsedPage = Number(query['page']);
  const parsedSize = Number(query['size']);

  return {
    q: typeof query['q'] === 'string' ? query['q'] : '',
    status,
    extra,
    sortKey: typeof query['sort'] === 'string' && query['sort'] ? query['sort'] : defaults.sortKey,
    sortDir: query['dir'] === 'desc' ? 'desc' : query['dir'] === 'asc' ? 'asc' : defaults.sortDir,
    page: Number.isFinite(parsedPage) && parsedPage > 0 ? Math.trunc(parsedPage) : 1,
    pageSize: Number.isFinite(parsedSize) && parsedSize > 0 ? Math.trunc(parsedSize) : defaults.pageSize
  };
}

export function readCrudReturnQueryParams(
  entityKey: string,
  userKey: string | number | undefined,
  defaults: CrudListDefaults,
  options: { resetPage?: boolean } = {}
): Record<string, string> {
  const stored = loadCrudListState(entityKey, userKey);
  if (!stored) {
    return {};
  }
  const allowed = defaults.allowedStatuses ?? ['all', 'active', 'inactive'];
  const extra: Record<string, string> = {};
  for (const extraKey of defaults.extraKeys ?? []) {
    const storedVal = stored.extra?.[extraKey];
    extra[extraKey] = typeof storedVal === 'string' ? storedVal : '';
  }

  const merged: CrudListState = {
    q: typeof stored.q === 'string' ? stored.q : '',
    status: typeof stored.status === 'string' && allowed.includes(stored.status)
      ? stored.status
      : defaults.status,
    extra,
    sortKey: typeof stored.sortKey === 'string' && stored.sortKey ? stored.sortKey : defaults.sortKey,
    sortDir: stored.sortDir === 'desc' || stored.sortDir === 'asc' ? stored.sortDir : defaults.sortDir,
    page: options.resetPage
      ? 1
      : (typeof stored.page === 'number' && stored.page > 0 ? Math.trunc(stored.page) : 1),
    pageSize: typeof stored.pageSize === 'number' && stored.pageSize > 0
      ? Math.trunc(stored.pageSize)
      : defaults.pageSize
  };
  return crudStateToQueryParams(merged, defaults);
}

export function hasAnyCrudQueryParam(
  query: Record<string, unknown>,
  extraKeys: readonly string[] = []
): boolean {
  const keys = ['q', 'status', 'sort', 'dir', 'page', 'size', ...extraKeys];
  return keys.some((key) => query[key] !== undefined);
}
