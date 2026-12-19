import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, shareReplay, switchMap, tap, throwError } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { AuthService } from '../auth.service';
import { PageQueryParams, PageResponse, normalizePageResponse } from '../models/pagination.models';

@Injectable({ providedIn: 'root' })
export class ApiTransportService {
  readonly http = inject(HttpClient);
  readonly config = inject(ApiConfigService);
  readonly readiness = inject(ApiReadinessService);
  readonly auth = inject(AuthService);
  private readonly listCache = new Map<string, Observable<unknown>>();

  constructor() {
    window.addEventListener('apex-auth-cleared', () => this.listCache.clear());
    window.addEventListener('apex-filial-changed', () => this.listCache.clear());
  }

  list<T>(endpoint: string, options: { refresh?: boolean } = {}): Observable<T[]> {
    const cacheKey = this.cacheKey(endpoint);
    if (options.refresh) {
      this.listCache.delete(cacheKey);
    }
    const cached = this.listCache.get(cacheKey) as Observable<T[]> | undefined;
    if (cached) {
      return cached;
    }

    const request = this.readiness.waitForApi().pipe(
      switchMap(() => this.http.get<T[] | PageResponse<T>>(this.config.apiUrl(endpoint))),
      map((res) => (Array.isArray(res) ? res : normalizePageResponse<T>(res).content)),
      catchError((error) => {
        this.listCache.delete(cacheKey);
        return throwError(() => error);
      }),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    this.listCache.set(cacheKey, request);
    return request;
  }

  listPage<T>(endpoint: string, query: PageQueryParams = {}): Observable<PageResponse<T>> {
    const params = this.buildParams({
      page: query.page !== undefined ? String(query.page) : undefined,
      size: query.size !== undefined ? String(query.size) : undefined,
      sort: query.sort,
      dir: query.dir,
      q: query.q,
      status: query.status
    });
    return this.getWithOptionalParams<T[] | PageResponse<T>>(endpoint, params).pipe(
      map((response) => normalizePageResponse<T>(response, query.page ?? 0, query.size ?? 20))
    );
  }

  getById<T>(endpoint: string, id: number | string): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() => this.http.get<T>(this.config.apiUrl(`${endpoint}/${id}`)))
    );
  }

  create<T>(endpoint: string, payload: Partial<T>): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() => this.http.post<T>(this.config.apiUrl(endpoint), payload)),
      tap(() => this.invalidate(endpoint))
    );
  }

  update<T>(endpoint: string, id: number | string, payload: Partial<T>): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() => this.http.put<T>(this.config.apiUrl(`${endpoint}/${id}`), payload)),
      tap(() => this.invalidate(endpoint))
    );
  }

  patch<T>(path: string, payload: object = {}): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() => this.http.patch<T>(this.config.apiUrl(path), payload)),
      tap(() => this.invalidate(path))
    );
  }

  reactivate<T>(path: string, payload: object = {}): Observable<T> {
    return this.patch<T>(path, payload);
  }

  delete<T>(path: string): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() => this.http.delete<T>(this.config.apiUrl(path))),
      tap(() => this.invalidate(path))
    );
  }

  getWithOptionalParams<T>(path: string, params?: HttpParams): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() =>
        params
          ? this.http.get<T>(this.config.apiUrl(path), { params })
          : this.http.get<T>(this.config.apiUrl(path))
      )
    );
  }

  postWithOptionalParams<T>(path: string, body: object, params?: HttpParams): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() =>
        params
          ? this.http.post<T>(this.config.apiUrl(path), body, { params })
          : this.http.post<T>(this.config.apiUrl(path), body)
      )
    );
  }

  postWithIdempotency<T>(
    path: string,
    body: object,
    idempotencyKey = this.newIdempotencyKey()
  ): Observable<T> {
    return this.readiness.waitForApi().pipe(
      switchMap(() =>
        this.http.post<T>(this.config.apiUrl(path), body, {
          headers: new HttpHeaders({ 'Idempotency-Key': idempotencyKey })
        })
      )
    );
  }

  buildParams(entries: Record<string, string | boolean | undefined>): HttpParams | undefined {
    let params = new HttpParams();
    let hasEntries = false;
    for (const [key, value] of Object.entries(entries)) {
      if (value !== undefined && String(value).trim() !== '') {
        params = params.set(key, typeof value === 'string' ? value.trim() : String(value));
        hasEntries = true;
      }
    }
    return hasEntries ? params : undefined;
  }

  invalidate(path: string): void {
    for (const key of this.listCache.keys()) {
      const endpoint = key.split('|')[0] ?? key;
      if (this.endpointMatches(endpoint, path)) {
        this.listCache.delete(key);
      }
    }
  }

  invalidateOperationalSaleData(): void {
    this.invalidate('/api/vendas');
    this.invalidate('/api/caixa');
    this.invalidate('/api/dashboard');
    this.invalidate('/api/financeiro');
    this.invalidate('/api/produtos');
  }

  newIdempotencyKey(): string {
    const browserCrypto = globalThis.crypto as Crypto & { randomUUID?: () => string };
    if (typeof browserCrypto?.randomUUID === 'function') {
      return browserCrypto.randomUUID();
    }
    const bytes = new Uint8Array(16);
    if (typeof browserCrypto?.getRandomValues === 'function') {
      browserCrypto.getRandomValues(bytes);
      return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    }
    return `${Date.now()}-${performance.now()}`;
  }

  private endpointMatches(endpoint: string, invalidatedPath: string): boolean {
    const normalize = (value: string) => {
      const base = (value.split('?')[0] ?? value).trim();
      return base.length > 1 && base.endsWith('/') ? base.slice(0, -1) : base;
    };
    const normalizedEndpoint = normalize(endpoint);
    const normalizedPath = normalize(invalidatedPath);
    return normalizedEndpoint === normalizedPath
      || normalizedEndpoint.startsWith(`${normalizedPath}/`)
      || normalizedPath.startsWith(`${normalizedEndpoint}/`);
  }

  private cacheKey(endpoint: string): string {
    const user = this.auth.user();
    const empresa = safeLocalStorage('apex.activeEmpresaId') ?? '1';
    const filial = safeLocalStorage('apex.activeFilialId') ?? '1';
    const roles = user?.roles?.join(',') ?? 'publico';
    return `${endpoint}|${user?.login ?? 'anon'}|${roles}|empresa:${empresa}|filial:${filial}`;
  }
}

function safeLocalStorage(key: string): string | null {
  try {
    return globalThis.localStorage?.getItem(key) ?? null;
  } catch {
    return null;
  }
}
