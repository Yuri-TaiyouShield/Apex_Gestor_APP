import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, catchError, filter, finalize, from, switchMap, take, throwError } from 'rxjs';

import { ApiConfigService } from './api-config.service';
import { AuthService } from './auth.service';
import { LicenseContextService } from './license-context.service';
import { SessionService } from './session.service';

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
const REFRESH_SKIP_PATHS = ['/api/auth/login', '/api/auth/refresh', '/api/auth/logout'];
const HEALTH_PROBE_PATHS = ['/actuator/health'];

type RefreshSignal = { state: 'idle' } | { state: 'done'; token: string } | { state: 'failed' };

@Injectable({ providedIn: 'root' })
export class AuthRefreshCoordinator {
  private isRefreshing = false;
  private readonly refreshState$ = new BehaviorSubject<RefreshSignal>({ state: 'idle' });

  refreshSingleFlight(auth: AuthService): Observable<string> {
    if (this.isRefreshing) {
      return this.refreshState$.pipe(
        filter((signal): signal is Exclude<RefreshSignal, { state: 'idle' }> => signal.state !== 'idle'),
        take(1),
        switchMap((signal) => (
          signal.state === 'done'
            ? from(Promise.resolve(signal.token))
            : throwError(() => new HttpErrorResponse({ status: 401 }))
        ))
      );
    }

    this.isRefreshing = true;
    this.refreshState$.next({ state: 'idle' });

    return auth.refresh().pipe(
      switchMap((response) => {
        const nextToken = response?.accessToken ?? '';
        if (!nextToken) {
          this.refreshState$.next({ state: 'failed' });
          return throwError(() => new HttpErrorResponse({ status: 401 }));
        }
        this.refreshState$.next({ state: 'done', token: nextToken });
        return from(Promise.resolve(nextToken));
      }),
      catchError((refreshErr) => {
        this.refreshState$.next({ state: 'failed' });
        return throwError(() => refreshErr);
      }),
      finalize(() => {
        this.isRefreshing = false;
      })
    );
  }
}

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const apiConfig = inject(ApiConfigService);
  const router = inject(Router);
  const licenseContext = inject(LicenseContextService);
  const session = inject(SessionService);
  const refreshCoordinator = inject(AuthRefreshCoordinator);

  if (!apiConfig.isApiRequest(request.url) || isHealthProbeRequest(request.url)) {
    return next(request);
  }

  const token = auth.accessToken();
  const baseHeaders: Record<string, string> = {
    'X-Client-Platform': platformLabel()
  };

  if (token) {
    baseHeaders['Authorization'] = `Bearer ${token}`;
  }

  if (MUTATING_METHODS.has(request.method.toUpperCase()) && !request.headers.has('X-XSRF-TOKEN')) {
    const xsrfToken = readCookie('XSRF-TOKEN');
    if (xsrfToken) {
      baseHeaders['X-XSRF-TOKEN'] = xsrfToken;
    }
  }

  return from(licenseContext.licenseHeaders()).pipe(
    switchMap((licenseHeaders) => {
      const authorizedRequest = request.clone({
        withCredentials: true,
        setHeaders: {
          ...baseHeaders,
          ...licenseHeaders
        }
      });

      return executeWithRefreshHandling(
        authorizedRequest,
        next,
        token,
        false,
        auth,
        session,
        router,
        refreshCoordinator
      );
    })
  );
};

function executeWithRefreshHandling(
  request: HttpRequest<unknown>,
  next: HttpHandlerFn,
  initialToken: string | null,
  alreadyRetried: boolean,
  auth: AuthService,
  session: SessionService,
  router: Router,
  refreshCoordinator: AuthRefreshCoordinator
): Observable<HttpEvent<unknown>> {
  return next(request).pipe(
    catchError((error) => {
      if (error?.status === 401) {
        if (!initialToken || alreadyRetried || isRefreshExcludedUrl(request.url)) {
          if (initialToken && !isRefreshExcludedUrl(request.url)) {
            forceExpiredLogout(auth, session, router);
          }
          return throwError(() => error);
        }

        if (typeof auth.refresh === 'function') {
          return refreshCoordinator.refreshSingleFlight(auth).pipe(
            switchMap((nextToken) => {
              const retried = request.clone({
                setHeaders: {
                  Authorization: `Bearer ${nextToken}`
                }
              });
              return executeWithRefreshHandling(
                retried,
                next,
                nextToken,
                true,
                auth,
                session,
                router,
                refreshCoordinator
              );
            }),
            catchError(() => {
              forceExpiredLogout(auth, session, router);
              return throwError(() => error);
            })
          );
        }

        forceExpiredLogout(auth, session, router);
      } else if (error?.status === 403) {
        const code = error?.error?.code;
        if (code === 'FEATURE_NOT_LICENSED') {
          session.setAccessIssue('Funcionalidade não contratada para o plano desta empresa.');
        } else if (code === 'SOD_VIOLATION') {
          session.setAccessIssue(error?.error?.detail ?? 'Operação bloqueada por segregação de funções (SoD).');
        } else {
          session.setAccessIssue('Acesso negado para este perfil.');
        }
      }
      return throwError(() => error);
    })
  );
}

function forceExpiredLogout(auth: AuthService, session: SessionService, router: Router): void {
  auth.logout('expired');
  session.setAccessIssue('Sessão expirada. Entre novamente para continuar.');
  const redirect = resolveExpiredRedirect(router.url);
  void router.navigate(['/login'], {
    queryParams: redirect ? { reason: 'session-expired', redirect } : { reason: 'session-expired' }
  });
}

function resolveExpiredRedirect(url: string | undefined): string | undefined {
  if (!url) {
    return undefined;
  }
  const qIndex = url.indexOf('?');
  const path = (qIndex >= 0 ? url.slice(0, qIndex) : url).split('#')[0];
  if (path !== '/login') {
    return url;
  }
  if (qIndex < 0) {
    return undefined;
  }
  const existing = new URLSearchParams(url.slice(qIndex + 1).split('#')[0]).get('redirect')?.trim();
  if (!existing) {
    return undefined;
  }
  return existing.split(/[?#]/)[0] === '/login' ? undefined : existing;
}

function isRefreshExcludedUrl(url: string): boolean {
  return REFRESH_SKIP_PATHS.some((path) => url.includes(path));
}

function isHealthProbeRequest(url: string): boolean {
  const trimmed = url.trim();
  if (!trimmed) {
    return false;
  }
  try {
    const pathname = trimmed.startsWith('/') ? trimmed.split(/[?#]/)[0] : new URL(trimmed).pathname;
    return HEALTH_PROBE_PATHS.some((path) => pathname === path || pathname.startsWith(`${path}/`));
  } catch {
    return false;
  }
}

function readCookie(name: string): string | null {
  const cookieString = globalThis.document?.cookie ?? '';
  if (!cookieString) {
    return null;
  }
  const prefix = `${name}=`;
  for (const part of cookieString.split(';')) {
    const trimmed = part.trim();
    if (trimmed.startsWith(prefix)) {
      const raw = trimmed.slice(prefix.length);
      try {
        return decodeURIComponent(raw);
      } catch {
        return raw;
      }
    }
  }
  return null;
}

function platformLabel(): string {
  const protocol = globalThis.location?.protocol ?? 'http:';
  if (window.apexDesktop?.isDesktop || protocol === 'app:') {
    return 'electron';
  }
  if (protocol === 'capacitor:' || protocol === 'ionic:') {
    return 'mobile';
  }
  return 'web';
}
