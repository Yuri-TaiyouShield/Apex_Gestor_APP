import { ErrorHandler, Injectable, Injector, NgZone, inject } from '@angular/core';

import { parseApiError } from './api-error';
import { TraceContextService, generateTraceId } from './trace.interceptor';
import { ToastService } from './ui/toast.service';

const SENSITIVE_PATTERN =
  /(?:authorization\s*[:=]\s*(?:bearer\s+)?[^\s,;]+|bearer\s+[a-z0-9\-_.~+/=]+|eyJ[a-zA-Z0-9_-]{8,}\.[a-zA-Z0-9_-]{8,}(?:\.[a-zA-Z0-9_-]+)?|(?:access_?token|refresh_?token|password|senha|secret|x-apex-license-key)\s*[:=]\s*[^\s,;]+)/gi;

export function sanitizeTelemetryMessage(raw: string): string {
  return raw
    .replace(SENSITIVE_PATTERN, '[REDACTED]')
    .replace(/\b\d{11,14}\b/g, '[DOC-REDACTED]')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 240);
}

@Injectable()
export class GlobalErrorHandler implements ErrorHandler {
  private readonly injector = inject(Injector);
  private readonly ngZone = inject(NgZone);

  handleError(error: unknown): void {
    const unwrapped = unwrapError(error);
    const traceContext = this.injector.get(TraceContextService, null);
    const isHttpError = isHttpLikeError(unwrapped);

    if (isHttpError) {
      const parsed = parseApiError(unwrapped);
      const traceId = parsed.traceId ?? traceContext?.lastTraceId() ?? generateTraceId();
      traceContext?.record(traceId);

      // Auth interceptor already notifies and redirects on 401 session expiration.
      if (parsed.status === 401) {
        return;
      }

      console.error('[ApexHttpError]', {
        traceId,
        status: parsed.status,
        code: parsed.code ?? 'HTTP_ERROR',
        summary: sanitizeTelemetryMessage(parsed.message)
      });

      this.notifyUser(
        `${parsed.message} (Código: ${traceId})`,
        parsed.title
      );
      return;
    }

    const traceId = traceContext?.lastTraceId() ?? generateTraceId();
    const rawName = unwrapped instanceof Error ? unwrapped.name : 'UnexpectedError';
    const rawMessage = unwrapped instanceof Error ? unwrapped.message : String(unwrapped ?? 'Erro desconhecido');

    console.error('[ApexUnhandledError]', {
      traceId,
      name: rawName,
      summary: sanitizeTelemetryMessage(rawMessage)
    });

    this.notifyUser(
      `Ocorreu uma falha inesperada no aplicativo. Tente novamente ou informe o código ${traceId}.`,
      'Erro inesperado'
    );
  }

  private notifyUser(message: string, title: string): void {
    const toast = this.injector.get(ToastService, null);
    if (!toast) {
      return;
    }
    this.ngZone.run(() => {
      toast.danger(message, title);
    });
  }
}

function unwrapError(error: unknown): unknown {
  if (error && typeof error === 'object' && 'rejection' in error) {
    const rejection = (error as { rejection?: unknown }).rejection;
    if (rejection !== undefined) {
      return rejection;
    }
  }
  return error;
}

function isHttpLikeError(value: unknown): boolean {
  if (!value || typeof value !== 'object') {
    return false;
  }
  return 'status' in value && typeof (value as { status?: unknown }).status === 'number';
}
