import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, exhaustMap, filter, finalize, map, of, shareReplay, take, tap, throwError, timeout, timer } from 'rxjs';

import { ApiConfigService } from './api-config.service';

interface HealthResponse {
  status?: string;
}

const DEFAULT_READINESS_TIMEOUT_MS = 8000;
const READINESS_CACHE_TTL_MS = 20_000;

@Injectable({ providedIn: 'root' })
export class ApiReadinessService {
  private readonly http = inject(HttpClient);
  private readonly config = inject(ApiConfigService);
  private lastReadyAt = 0;
  private lastReadyUrl = '';
  private inFlightUrl = '';
  private inFlight$: Observable<void> | null = null;

  waitForApi(timeoutMs = DEFAULT_READINESS_TIMEOUT_MS): Observable<void> {
    const healthUrl = this.config.healthUrl();
    if (this.lastReadyAt > 0 && this.lastReadyUrl === healthUrl && Date.now() - this.lastReadyAt < READINESS_CACHE_TTL_MS) {
      return of(undefined);
    }

    if (!this.inFlight$ || this.inFlightUrl !== healthUrl) {
      this.inFlightUrl = healthUrl;
      this.inFlight$ = timer(0, 1500).pipe(
        exhaustMap(() => this.http.get<HealthResponse>(healthUrl).pipe(
          map((response) => response.status === 'UP'),
          catchError(() => of(false))
        )),
        filter(Boolean),
        take(1),
        tap(() => {
          this.lastReadyAt = Date.now();
          this.lastReadyUrl = healthUrl;
        }),
        map(() => undefined),
        finalize(() => {
          this.inFlight$ = null;
          this.inFlightUrl = '';
        }),
        shareReplay({ bufferSize: 1, refCount: true })
      );
    }

    return this.inFlight$.pipe(
      timeout({
        first: timeoutMs,
        with: () => throwError(() => new Error('API_UNAVAILABLE'))
      })
    );
  }
}
