import { HttpErrorResponse, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { catchError, tap, throwError } from 'rxjs';

import { ApiConfigService } from './api-config.service';

export const TRACE_ID_HEADER = 'X-Trace-Id';

let traceSeq = 0;

export function generateTraceId(): string {
  const cryptoApi = globalThis.crypto as (Crypto & { randomUUID?: () => string }) | undefined;
  if (typeof cryptoApi?.randomUUID === 'function') {
    return cryptoApi.randomUUID();
  }
  const bytes = new Uint8Array(16);
  if (typeof cryptoApi?.getRandomValues === 'function') {
    cryptoApi.getRandomValues(bytes);
    return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  }
  traceSeq = (traceSeq + 1) >>> 0;
  return `tr-${Date.now().toString(36)}-${traceSeq.toString(36).padStart(6, '0')}`;
}

@Injectable({ providedIn: 'root' })
export class TraceContextService {
  readonly lastTraceId = signal<string | null>(null);

  record(traceId: string | null | undefined): void {
    const trimmed = traceId?.trim();
    if (trimmed) {
      this.lastTraceId.set(trimmed);
    }
  }
}

export const traceInterceptor: HttpInterceptorFn = (request, next) => {
  const apiConfig = inject(ApiConfigService, { optional: true });
  const traceContext = inject(TraceContextService);

  const isApiTarget = typeof apiConfig?.isApiRequest === 'function'
    ? apiConfig.isApiRequest(request.url)
    : request.url.startsWith('/api/') || request.url.startsWith('/actuator/');

  if (!isApiTarget || isHealthProbeRequest(request.url)) {
    return next(request);
  }

  const outboundTraceId = request.headers.get(TRACE_ID_HEADER)?.trim() || generateTraceId();
  traceContext.record(outboundTraceId);

  const tracedRequest = request.headers.has(TRACE_ID_HEADER)
    ? request
    : request.clone({ setHeaders: { [TRACE_ID_HEADER]: outboundTraceId } });

  return next(tracedRequest).pipe(
    tap((event) => {
      if (event instanceof HttpResponse) {
        const responseTraceId = event.headers.get(TRACE_ID_HEADER) ?? outboundTraceId;
        traceContext.record(responseTraceId);
      }
    }),
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        const responseTraceId = error.headers?.get(TRACE_ID_HEADER) ?? outboundTraceId;
        traceContext.record(responseTraceId);
      }
      return throwError(() => error);
    })
  );
};

function isHealthProbeRequest(url: string): boolean {
  const trimmed = url.trim();
  if (!trimmed) {
    return false;
  }
  try {
    const pathname = trimmed.startsWith('/') ? trimmed.split(/[?#]/)[0] : new URL(trimmed).pathname;
    return pathname === '/actuator/health' || pathname.startsWith('/actuator/health/');
  } catch {
    return false;
  }
}
