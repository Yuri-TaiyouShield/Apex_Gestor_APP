import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';

import { GlobalErrorHandler, sanitizeTelemetryMessage } from './global-error.handler';
import { TraceContextService } from './trace.interceptor';
import { ToastService } from './ui/toast.service';

describe('GlobalErrorHandler', () => {
  let handler: GlobalErrorHandler;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let traceContext: TraceContextService;
  let consoleErrorSpy: jasmine.Spy;

  beforeEach(() => {
    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['danger']);
    consoleErrorSpy = spyOn(console, 'error');

    TestBed.configureTestingModule({
      providers: [
        GlobalErrorHandler,
        TraceContextService,
        { provide: ToastService, useValue: toastSpy }
      ]
    });

    handler = TestBed.inject(GlobalErrorHandler);
    traceContext = TestBed.inject(TraceContextService);
  });

  it('sanitiza tokens e documentos antes de registrar telemetria', () => {
    const clean = sanitizeTelemetryMessage(
      'Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abc senha=SuperSecret1 CPF 12345678909'
    );
    expect(clean).not.toContain('eyJhbGciOiJIUzI1NiJ9');
    expect(clean).not.toContain('SuperSecret1');
    expect(clean).not.toContain('12345678909');
    expect(clean).toContain('[REDACTED]');
    expect(clean).toContain('[DOC-REDACTED]');
  });

  it('captura erros não tratados sem expor stacktrace ao usuário e exibe toast com código', () => {
    traceContext.record('trace-ui-77');

    handler.handleError(new Error('Falha interna Bearer segredo-jwt-token'));

    expect(toastSpy.danger).toHaveBeenCalledWith(
      'Ocorreu uma falha inesperada no aplicativo. Tente novamente ou informe o código trace-ui-77.',
      'Erro inesperado'
    );
    const loggedPayload = consoleErrorSpy.calls.mostRecent().args[1] as { traceId: string; summary: string };
    expect(loggedPayload.traceId).toBe('trace-ui-77');
    expect(loggedPayload.summary).not.toContain('segredo-jwt-token');
  });

  it('exibe toast amigável em HttpErrorResponse 500 ignorando HTML/stacktrace e ignora 401', () => {
    handler.handleError(
      new HttpErrorResponse({
        status: 500,
        headers: new HttpHeaders({ 'X-Trace-Id': 'srv-500-xyz' }),
        error: '<html><body>Internal Stacktrace at Java.java:10</body></html>'
      })
    );

    expect(toastSpy.danger).toHaveBeenCalledTimes(1);
    const msg = toastSpy.danger.calls.mostRecent().args[0];
    expect(msg).toContain('srv-500-xyz');
    expect(msg).not.toContain('<html>');
    expect(msg).not.toContain('Java.java');

    toastSpy.danger.calls.reset();
    handler.handleError(new HttpErrorResponse({ status: 401 }));
    expect(toastSpy.danger).not.toHaveBeenCalled();
  });
});
