export interface PageQueryParams {
  page?: number;
  size?: number;
  sort?: string;
  dir?: 'asc' | 'desc';
  q?: string;
  status?: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first?: boolean;
  last?: boolean;
  empty?: boolean;
}

export function isPageResponse<T>(value: unknown): value is PageResponse<T> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    return false;
  }
  const candidate = value as Partial<PageResponse<T>>;
  return Array.isArray(candidate.content) && typeof candidate.totalElements === 'number';
}

export function normalizePageResponse<T>(
  raw: T[] | PageResponse<T> | null | undefined,
  fallbackPage = 0,
  fallbackSize = 20
): PageResponse<T> {
  if (isPageResponse<T>(raw)) {
    return {
      ...raw,
      first: raw.first ?? raw.number === 0,
      last: raw.last ?? raw.number + 1 >= Math.max(1, raw.totalPages),
      empty: raw.empty ?? raw.content.length === 0
    };
  }
  const items = Array.isArray(raw) ? raw : [];
  const size = Math.max(1, fallbackSize || items.length || 20);
  const totalPages = Math.max(1, Math.ceil(items.length / size));
  return {
    content: items,
    totalElements: items.length,
    totalPages,
    number: fallbackPage,
    size,
    first: fallbackPage === 0,
    last: fallbackPage + 1 >= totalPages,
    empty: items.length === 0
  };
}
