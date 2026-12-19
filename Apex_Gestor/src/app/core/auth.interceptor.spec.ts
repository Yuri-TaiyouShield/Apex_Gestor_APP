import { HttpErrorResponse, HttpEvent, HttpRequest } from '@angular/common/http';
import { Router } from '@angular/router';
import { EnvironmentInjector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Observable, Subject, firstValueFrom, of, throwError } from 'rxjs';

import { ApiConfigService } from './api-config.service';
import { AuthRefreshCoordinator, authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { LicenseContextService } from './license-context.service';
import { SessionService } from './session.service';

describe('authInterceptor', () => {
  let captured: HttpRequest<unknown> | undefined;
  let backend: Observable<HttpEvent<unknown>>;

  function configureBackend(
    behavior: 'ok' | 'unauthorized' | 'forbidden' | 'featureNotLicensed' | 'sodViolation'
  ): Observable<HttpEvent<unknown>> {
    if (behavior === 'ok') {
      backend = of({ body: [] } as HttpEvent<unknown>);
      return backend;
    }
    if (behavior === 'featureNotLicensed') {
      backend = throwError(() => new HttpErrorResponse({
        status: 403,
        error: { code: 'FEATURE_NOT_LICENSED', detail: 'Funcionalidade nao contratada.' }
      }));
      return backend;
    }
    if (behavior === 'sodViolation') {
      backend = throwError(() => new HttpErrorResponse({
        status: 403,
        error: { code: 'SOD_VIOLATION', detail: 'Autoaprovacao bloqueada por SoD.' }
      }));
      return backend;
    }
    const failing = throwError(() => new HttpErrorResponse({ status: behavior === 'forbidden' ? 403 : 401 }));
    backend = failing;
    return backend;
  }

  /** Executa o interceptor em contexto de DI (exigência de `inject()` em function interceptors). */
  function runInterceptor(request: HttpRequest<unknown>): Observable<HttpEvent<unknown>> {
    const next = (req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> => {
      captured = req;
      return backend;
    };
    return runInInjectionContext(TestBed.inject(EnvironmentInjector), () => authInterceptor(request, next));
  }

  function configureTestBed(options: { accessToken?: string | null; routerUrl?: string } = {}): {
    logout: jasmine.Spy;
    setAccessIssue: jasmine.Spy;
    navigate: jasmine.Spy;
  } {
    const logout = jasmine.createSpy('logout');
    const setAccessIssue = jasmine.createSpy('setAccessIssue');
    const navigate = jasmine.createSpy('navigate').and.resolveTo(true);
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: { accessToken: () => options.accessToken ?? null, logout } },
        { provide: LicenseContextService, useValue: { licenseHeaders: () => Promise.resolve({ 'X-License-Tenant': 'hml' }) } },
        { provide: SessionService, useValue: { setAccessIssue } },
        { provide: Router, useValue: { navigate, url: options.routerUrl ?? '/pos' } }
      ]
    });
    return { logout, setAccessIssue, navigate };
  }

  it('anexa plataforma, licença e Authorization nas chamadas da API', async () => {
    configureTestBed({ accessToken: 'token-secret' });
    configureBackend('ok');

    await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')).toPromise();

    expect(captured?.headers.get('Authorization')).toBe('Bearer token-secret');
    expect(captured?.headers.get('X-Client-Platform')).toBe('web');
    expect(captured?.headers.get('X-License-Tenant')).toBe('hml');
  });

  it('repasa chamadas fora da API sem cabeçalhos sensíveis', async () => {
    configureTestBed({ accessToken: 'token-secret' });
    configureBackend('ok');

    await runInterceptor(new HttpRequest('GET', 'assets/config.json')).toPromise();

    expect(captured?.headers.get('Authorization')).toBeNull();
    expect(captured?.headers.get('X-License-Tenant')).toBeNull();
  });

  it('encerra a sessão e redireciona no 401', async () => {
    const spies = configureTestBed({ accessToken: 'token-secret' });
    configureBackend('unauthorized');

    let capturedError: unknown;
    try {
      await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')).toPromise();
    } catch (error) {
      capturedError = error;
    }

    expect(spies.logout).toHaveBeenCalledWith('expired');
    expect(spies.setAccessIssue).toHaveBeenCalledWith('Sessão expirada. Entre novamente para continuar.');
    expect(spies.navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { reason: 'session-expired', redirect: '/pos' }
    });
    expect(capturedError).toBeInstanceOf(HttpErrorResponse);
  });

  it('não redireciona nem encerra sessão no 401 quando não há token ativo (visita anônima em rota pública)', async () => {
    const spies = configureTestBed({ accessToken: null });
    configureBackend('unauthorized');

    try {
      await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')).toPromise();
    } catch {
      // esperado
    }

    expect(spies.logout).not.toHaveBeenCalled();
    expect(spies.setAccessIssue).not.toHaveBeenCalled();
    expect(spies.navigate).not.toHaveBeenCalled();
  });

  it('avisa acesso negado no 403 sem encerrar a sessão', async () => {
    const spies = configureTestBed({ accessToken: 'token-secret' });
    configureBackend('forbidden');

    let capturedError: unknown;
    try {
      await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/financeiro/auditoria')).toPromise();
    } catch (error) {
      capturedError = error;
    }

    expect(spies.setAccessIssue).toHaveBeenCalledWith('Acesso negado para este perfil.');
    expect(spies.logout).not.toHaveBeenCalled();
    expect(spies.navigate).not.toHaveBeenCalled();
    expect(capturedError).toBeInstanceOf(HttpErrorResponse);
  });

  it('diferencia 403 FEATURE_NOT_LICENSED de erro de perfil RBAC', async () => {
    const spies = configureTestBed({ accessToken: 'token-secret' });
    configureBackend('featureNotLicensed');

    try {
      await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/financeiro/governanca/politicas-sod')).toPromise();
    } catch {
      // esperado
    }

    expect(spies.setAccessIssue).toHaveBeenCalledWith('Funcionalidade não contratada para o plano desta empresa.');
    expect(spies.logout).not.toHaveBeenCalled();
  });

  it('diferencia 403 SOD_VIOLATION na mensagem de acesso', async () => {
    const spies = configureTestBed({ accessToken: 'token-secret' });
    configureBackend('sodViolation');

    try {
      await runInterceptor(new HttpRequest('POST', 'http://127.0.0.1:8080/api/financeiro/governanca/validacao-aprovacao', {})).toPromise();
    } catch {
      // esperado
    }

    expect(spies.setAccessIssue).toHaveBeenCalledWith('Autoaprovacao bloqueada por SoD.');
  });

  it('declara X-Client-Platform electron quando executando dentro do Electron', async () => {
    (window as unknown as { apexDesktop?: { isDesktop: boolean } }).apexDesktop = { isDesktop: true };
    try {
      configureTestBed({ accessToken: 'token-secret' });
      configureBackend('ok');

      await runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')).toPromise();

      expect(captured?.headers.get('X-Client-Platform')).toBe('electron');
    } finally {
      delete (window as unknown as { apexDesktop?: unknown }).apexDesktop;
    }
  });

  it('nunca anexa Authorization, headers de licença ou withCredentials em URLs externas contendo /api/', async () => {
    configureTestBed({ accessToken: 'token-secret' });
    configureBackend('ok');

    await firstValueFrom(runInterceptor(new HttpRequest('GET', 'https://evil.example.com/api/v1/steal')));

    expect(captured?.headers.get('Authorization')).toBeNull();
    expect(captured?.headers.get('X-License-Tenant')).toBeNull();
    expect(captured?.withCredentials).toBeFalse();
  });

  it('anexa X-XSRF-TOKEN em requisições mutantes quando cookie XSRF-TOKEN está presente', async () => {
    document.cookie = 'XSRF-TOKEN=xsrf-abc-123; path=/';
    try {
      configureTestBed({ accessToken: 'token-secret' });
      configureBackend('ok');

      await firstValueFrom(runInterceptor(new HttpRequest('POST', 'http://127.0.0.1:8080/api/produtos', {})));

      expect(captured?.headers.get('X-XSRF-TOKEN')).toBe('xsrf-abc-123');
      expect(captured?.withCredentials).toBeTrue();
    } finally {
      document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
    }
  });

  it('coordena refresh single-flight no 401 e reenvia requisições em fila antes de deslogar', async () => {
    const refreshSubject = new Subject<{ accessToken: string }>();
    const refreshSpy = jasmine.createSpy('refresh').and.returnValue(refreshSubject.asObservable());
    const logout = jasmine.createSpy('logout');
    const setAccessIssue = jasmine.createSpy('setAccessIssue');
    const navigate = jasmine.createSpy('navigate').and.resolveTo(true);

    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: { accessToken: () => 'expired-token', logout, refresh: refreshSpy } },
        { provide: ApiConfigService, useValue: { isApiRequest: (url: string) => url.includes('127.0.0.1:8080') } },
        { provide: LicenseContextService, useValue: { licenseHeaders: () => Promise.resolve({}) } },
        { provide: SessionService, useValue: { setAccessIssue } },
        { provide: Router, useValue: { navigate, url: '/products' } },
        AuthRefreshCoordinator
      ]
    });

    const attempts = new Map<string, number>();
    const next = (req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> => {
      const count = (attempts.get(req.url) ?? 0) + 1;
      attempts.set(req.url, count);
      if (count === 1) {
        return throwError(() => new HttpErrorResponse({ status: 401 }));
      }
      return of({ body: { url: req.url, auth: req.headers.get('Authorization') } } as HttpEvent<unknown>);
    };

    const req1 = firstValueFrom(
      runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
        authInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos'), next)
      )
    );
    const req2 = firstValueFrom(
      runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
        authInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/clientes'), next)
      )
    );

    await Promise.resolve();
    expect(refreshSpy).toHaveBeenCalledTimes(1);

    refreshSubject.next({ accessToken: 'fresh-token-999' });
    refreshSubject.complete();

    const [res1, res2] = await Promise.all([req1, req2]);
    expect((res1 as unknown as { body: { auth: string } }).body.auth).toBe('Bearer fresh-token-999');
    expect((res2 as unknown as { body: { auth: string } }).body.auth).toBe('Bearer fresh-token-999');
    expect(logout).not.toHaveBeenCalled();
  });

  it('preserva o query param redirect ao expirar sessão já na rota /login sem sobrescrever com /login', async () => {
    const spies = configureTestBed({
      accessToken: 'token-secret',
      routerUrl: '/login?reason=inactivity&redirect=%2Fcashier'
    });
    configureBackend('unauthorized');

    try {
      await firstValueFrom(runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')));
    } catch {
      // esperado
    }

    expect(spies.navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { reason: 'session-expired', redirect: '/cashier' }
    });

    TestBed.resetTestingModule();
    const bareLoginSpies = configureTestBed({
      accessToken: 'token-secret',
      routerUrl: '/login'
    });
    configureBackend('unauthorized');

    try {
      await firstValueFrom(runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/api/produtos')));
    } catch {
      // esperado
    }

    expect(bareLoginSpies.navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { reason: 'session-expired' }
    });
  });

  it('não anexa withCredentials nem headers customizados em probes /actuator/health', async () => {
    configureTestBed({ accessToken: 'token-secret' });
    configureBackend('ok');

    await firstValueFrom(runInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/actuator/health')));

    expect(captured?.withCredentials).toBeFalse();
    expect(captured?.headers.get('Authorization')).toBeNull();
    expect(captured?.headers.get('X-Client-Platform')).toBeNull();
    expect(captured?.headers.get('X-License-Tenant')).toBeNull();
  });
});
