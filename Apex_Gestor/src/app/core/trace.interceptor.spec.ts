import { HttpHeaders, HttpRequest, HttpResponse } from '@angular/common/http';
import { EnvironmentInjector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of } from 'rxjs';

import { ApiConfigService } from './api-config.service';
import { TRACE_ID_HEADER, TraceContextService, traceInterceptor } from './trace.interceptor';

describe('traceInterceptor', () => {
  it('anexa X-Trace-Id nas chamadas de API e captura o X-Trace-Id retornado pelo servidor', async () => {
    TestBed.configureTestingModule({
      providers: [
        TraceContextService,
        { provide: ApiConfigService, useValue: { isApiRequest: (url: string) => url.startsWith('/api/') } }
      ]
    });

    const traceContext = TestBed.inject(TraceContextService);
    let sentTraceId: string | null = null;

    await firstValueFrom(
      runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
        traceInterceptor(new HttpRequest('GET', '/api/produtos'), (req) => {
          sentTraceId = req.headers.get(TRACE_ID_HEADER);
          return of(
            new HttpResponse({
              status: 200,
              headers: new HttpHeaders({ [TRACE_ID_HEADER]: 'srv-trace-999' }),
              body: []
            })
          );
        })
      )
    );

    expect(sentTraceId).toBeTruthy();
    expect(traceContext.lastTraceId()).toBe('srv-trace-999');
  });

  it('não injeta X-Trace-Id em URLs externas fora da API', async () => {
    TestBed.configureTestingModule({
      providers: [
        TraceContextService,
        { provide: ApiConfigService, useValue: { isApiRequest: () => false } }
      ]
    });

    let capturedHeaders: HttpHeaders | undefined;

    await firstValueFrom(
      runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
        traceInterceptor(new HttpRequest('GET', 'https://cdn.example.com/logo.png'), (req) => {
          capturedHeaders = req.headers;
          return of(new HttpResponse({ status: 200, body: null }));
        })
      )
    );

    expect(capturedHeaders?.has(TRACE_ID_HEADER)).toBeFalse();
  });

  it('não injeta X-Trace-Id em probes /actuator/health para evitar preflight CORS', async () => {
    TestBed.configureTestingModule({
      providers: [
        TraceContextService,
        { provide: ApiConfigService, useValue: { isApiRequest: () => true } }
      ]
    });

    let capturedHeaders: HttpHeaders | undefined;

    await firstValueFrom(
      runInInjectionContext(TestBed.inject(EnvironmentInjector), () =>
        traceInterceptor(new HttpRequest('GET', 'http://127.0.0.1:8080/actuator/health'), (req) => {
          capturedHeaders = req.headers;
          return of(new HttpResponse({ status: 200, body: { status: 'UP' } }));
        })
      )
    );

    expect(capturedHeaders?.has(TRACE_ID_HEADER)).toBeFalse();
  });
});
