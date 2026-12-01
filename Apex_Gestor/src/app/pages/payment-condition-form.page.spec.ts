import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  checkmarkDoneOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { saveCrudListState } from '../core/crud-list-state';
import { CondicaoPagamento } from '../core/models';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { PaymentConditionFormPage } from './payment-condition-form.page';

describe('PaymentConditionFormPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupForm(idParam?: string) {
    sessionStorage.clear();
    saveCrudListState(
      'paymentConditions',
      { q: 'PIX', status: 'active', extra: { tipo: 'PIX' }, sortKey: 'nome', sortDir: 'asc', page: 2, pageSize: 20 },
      4
    );

    TestBed.configureTestingModule({
      imports: [PaymentConditionFormPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 4, login: 'fin' }) } },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap(idParam ? { id: idParam } : {})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(PaymentConditionFormPage);
    fixture.detectChanges();
    return {
      fixture,
      component: fixture.componentInstance,
      el: fixture.nativeElement as HTMLElement,
      router: TestBed.inject(Router)
    };
  }

  beforeEach(() => {
    addIcons({
      'alert-circle-outline': alertCircleOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'create', 'update']);
    apiSpy.list.and.returnValue(of([
      {
        idCondicaoPagamento: 7,
        nome: 'Boleto 30d',
        tipoPagamento: 'BOLETO',
        quantidadeParcelas: 1,
        prazoDias: 30,
        percentual: 100,
        status: 1
      }
    ]));
    apiSpy.create.and.returnValue(of({ idCondicaoPagamento: 15, nome: 'PIX Parcelado' } as CondicaoPagamento));
    apiSpy.update.and.returnValue(of({ idCondicaoPagamento: 7, nome: 'Boleto 45d' } as CondicaoPagamento));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('valida obrigatorios, cria condicao em pagina propria e retorna preservando filtros', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();

    component.form.patchValue({
      nome: 'PIX Parcelado',
      tipoPagamento: 'PIX',
      quantidadeParcelas: 2,
      prazoDias: 15,
      percentual: 100
    });
    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    expect(navSpy).toHaveBeenCalledWith(['/payment-conditions'], {
      queryParams: { q: 'PIX', status: 'active', tipo: 'PIX' }
    });
  });

  it('carrega edicao via listagem, trata erro do backend e confirma saida dirty', async () => {
    const { component, router } = setupForm('7');
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/condicoes-pagamento');
    expect(component.form.controls.nome.value).toBe('Boleto 30d');

    component.form.patchValue({ prazoDias: 45 });
    component.form.markAsDirty();
    dialogSpy.confirm.and.resolveTo(false);
    await component.cancel();
    expect(navSpy).not.toHaveBeenCalled();

    apiSpy.update.and.returnValue(throwError(() => ({
      status: 400,
      error: { detail: 'Prazo inválido.', violations: ['prazoDias: inválido'] }
    })));
    component.save(false);
    expect(component.form.controls.prazoDias.errors?.['server']).toBe('inválido');
  });
});
