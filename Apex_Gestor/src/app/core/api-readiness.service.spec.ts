import { HttpClient } from '@angular/common/http';
import { fakeAsync, TestBed, tick } from '@angular/core/testing';
import { delay, of, throwError } from 'rxjs';

import { ApiConfigService } from './api-config.service';
import { ApiReadinessService } from './api-readiness.service';

describe('ApiReadinessService', () => {
  let http: jasmine.SpyObj<HttpClient>;
  let service: ApiReadinessService;

  beforeEach(() => {
    http = jasmine.createSpyObj<HttpClient>('HttpClient', ['get']);
    TestBed.configureTestingModule({
      providers: [
        ApiReadinessService,
        { provide: HttpClient, useValue: http },
        { provide: ApiConfigService, useValue: { healthUrl: () => 'http://127.0.0.1:8080/actuator/health' } }
      ]
    });
    service = TestBed.inject(ApiReadinessService);
  });

  it('libera a fila operacional quando a API responde UP no primeiro ping', fakeAsync(() => {
    http.get.and.returnValue(of({ status: 'UP' }));

    let liberated = false;
    service.waitForApi().subscribe(() => { liberated = true; });

    tick();

    expect(liberated).toBeTrue();
    expect(http.get).toHaveBeenCalledWith('http://127.0.0.1:8080/actuator/health');
  }));

  it('repete o polling de saúde até a API voltar', fakeAsync(() => {
    http.get.and.returnValues(
      throwError(() => new Error('offline')) as never,
      of({ status: 'UP' }) as never
    );

    let liberated = false;
    service.waitForApi().subscribe(() => { liberated = true; });

    tick();       // primeiro ping falha
    tick(1500);   // segundo ping responde UP

    expect(liberated).toBeTrue();
    expect(http.get).toHaveBeenCalledTimes(2);
  }));

  it('trata falha de saúde como indisponível e estoura o prazo com API_UNAVAILABLE', fakeAsync(() => {
    http.get.and.returnValue(throwError(() => new Error('down')));

    let error: unknown;
    service.waitForApi(600).subscribe({
      next: () => fail('não deveria liberar'),
      error: (failure: unknown) => { error = failure; }
    });

    tick();
    tick(600);

    expect(error).toBeInstanceOf(Error);
    expect(error instanceof Error ? error.message : '').toBe('API_UNAVAILABLE');
    expect(http.get).toHaveBeenCalledTimes(1);
  }));

  it('considera status diferente de UP como não pronto', fakeAsync(() => {
    http.get.and.returnValue(of({ status: 'DOWN' }));

    let error: unknown;
    service.waitForApi(600).subscribe({
      next: () => fail('não deveria liberar'),
      error: (failure: unknown) => { error = failure; }
    });

    tick();
    tick(600);

    expect(error instanceof Error ? error.message : '').toBe('API_UNAVAILABLE');
  }));

  it('usa exhaustMap para não cancelar probe lento em voo e mantém timeout padrão de 8000ms', fakeAsync(() => {
    http.get.and.returnValue(of({ status: 'UP' }).pipe(delay(2000)));

    let liberated = false;
    service.waitForApi().subscribe(() => { liberated = true; });

    tick(1500); // segundo tick do timer(0, 1500) não deve disparar outra requisição
    expect(http.get).toHaveBeenCalledTimes(1);
    expect(liberated).toBeFalse();

    tick(500); // aos 2000ms o probe único responde UP
    expect(liberated).toBeTrue();
    expect(http.get).toHaveBeenCalledTimes(1);
  }));

  it('estoura o timeout padrão em 8000ms quando a API permanece indisponível', fakeAsync(() => {
    http.get.and.returnValue(throwError(() => new Error('offline')));

    let error: unknown;
    service.waitForApi().subscribe({
      next: () => fail('não deveria liberar'),
      error: (failure: unknown) => { error = failure; }
    });

    tick(7999);
    expect(error).toBeUndefined();

    tick(1);
    expect(error).toBeInstanceOf(Error);
    expect(error instanceof Error ? error.message : '').toBe('API_UNAVAILABLE');
  }));

  it('reutiliza cache de readiness dentro do TTL e revalida após expirar', fakeAsync(() => {
    http.get.and.returnValue(of({ status: 'UP' }));

    let calls = 0;
    service.waitForApi().subscribe(() => { calls++; });
    tick();
    expect(calls).toBe(1);
    expect(http.get).toHaveBeenCalledTimes(1);

    tick(10_000);
    service.waitForApi().subscribe(() => { calls++; });
    tick();
    expect(calls).toBe(2);
    expect(http.get).toHaveBeenCalledTimes(1);

    tick(10_001);
    service.waitForApi().subscribe(() => { calls++; });
    tick();
    expect(calls).toBe(3);
    expect(http.get).toHaveBeenCalledTimes(2);
  }));

  it('compartilha o mesmo probe em voo entre chamadas simultâneas', fakeAsync(() => {
    http.get.and.returnValue(of({ status: 'UP' }).pipe(delay(300)));

    let doneCount = 0;
    service.waitForApi().subscribe(() => { doneCount++; });
    service.waitForApi().subscribe(() => { doneCount++; });

    tick(300);
    expect(doneCount).toBe(2);
    expect(http.get).toHaveBeenCalledTimes(1);
  }));
});
