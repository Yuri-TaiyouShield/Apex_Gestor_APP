import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, exhaustMap, filter, map, of, take, throwError, timeout, timer } from 'rxjs';

import { ApiConfigService } from './api-config.service';

interface HealthResponse {
  status?: string;
}

@Injectable({ providedIn: 'root' })
export class ApiReadinessService {
  private readonly http = inject(HttpClient);
  private readonly config = inject(ApiConfigService);

  waitForApi(timeoutMs = globalThis.location?.protocol === 'https:' ? 60000 : 8000): Observable<void> {
    return timer(0, 1500).pipe(
      exhaustMap(() => this.http.get<HealthResponse>(this.config.healthUrl()).pipe(
        map((response) => response.status === 'UP'),
        catchError(() => of(false))
      )),
      filter(Boolean),
      take(1),
      map(() => undefined),
      timeout({
        first: timeoutMs,
        with: () => throwError(() => new Error('API_UNAVAILABLE'))
      })
    );
  }
}
