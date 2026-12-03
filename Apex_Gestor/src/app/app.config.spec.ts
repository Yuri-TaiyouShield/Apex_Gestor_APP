import { CurrencyPipe } from '@angular/common';
import { DEFAULT_CURRENCY_CODE, ErrorHandler, LOCALE_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { appConfig } from './app.config';
import { GlobalErrorHandler } from './core/global-error.handler';

describe('appConfig (pt-BR localization & GlobalErrorHandler)', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [appConfig.providers, CurrencyPipe]
    });
  });

  it('configura LOCALE_ID como pt-BR, DEFAULT_CURRENCY_CODE como BRL e formata moeda corretamente', () => {
    expect(TestBed.inject(LOCALE_ID)).toBe('pt-BR');
    expect(TestBed.inject(DEFAULT_CURRENCY_CODE)).toBe('BRL');

    const currencyPipe = TestBed.inject(CurrencyPipe);
    const formatted = currencyPipe.transform(1234.56) ?? '';
    expect(formatted.replace(/\s+/g, ' ')).toBe('R$ 1.234,56');
  });

  it('registra GlobalErrorHandler como ErrorHandler padrão da aplicação', () => {
    const handler = TestBed.inject(ErrorHandler);
    expect(handler instanceof GlobalErrorHandler).toBeTrue();
  });
});
