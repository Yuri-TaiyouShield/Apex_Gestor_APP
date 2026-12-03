import { registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import {
  ApplicationConfig,
  DEFAULT_CURRENCY_CODE,
  ErrorHandler,
  LOCALE_ID,
  provideAppInitializer,
  provideZoneChangeDetection
} from '@angular/core';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { provideRouter, withComponentInputBinding, withPreloading } from '@angular/router';
import { RouteReuseStrategy } from '@angular/router';
import { provideIonicAngular } from '@ionic/angular/standalone';

import { routes } from './app.routes';
import { ApexRouteReuseStrategy } from './core/apex-route-reuse.strategy';
import { authInterceptor } from './core/auth.interceptor';
import { GlobalErrorHandler } from './core/global-error.handler';
import { IdlePreloadStrategy } from './core/idle-preload.strategy';
import { traceInterceptor } from './core/trace.interceptor';

registerLocaleData(localePt);
registerLocaleData(localePt, 'pt-BR');

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true, runCoalescing: true }),
    provideAppInitializer(() => import('./core/lazy-icons').then((m) => m.registerLazyIcons())),
    { provide: LOCALE_ID, useValue: 'pt-BR' },
    { provide: DEFAULT_CURRENCY_CODE, useValue: 'BRL' },
    { provide: ErrorHandler, useClass: GlobalErrorHandler },
    provideIonicAngular({
      mode: 'md'
    }),
    {
      provide: RouteReuseStrategy,
      useClass: ApexRouteReuseStrategy
    },
    provideRouter(routes, withPreloading(IdlePreloadStrategy), withComponentInputBinding()),
    provideHttpClient(withFetch(), withInterceptors([traceInterceptor, authInterceptor]))
  ]
};
