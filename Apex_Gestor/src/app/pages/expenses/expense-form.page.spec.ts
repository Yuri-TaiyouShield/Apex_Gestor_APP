import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  checkmarkDoneOutline,
  returnDownBackOutline,
  shieldCheckmarkOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { Despesa } from '../../core/models';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ExpenseFormPage } from './expense-form.page';

describe('ExpenseFormPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupForm(idParam?: string) {
    sessionStorage.clear();
    saveCrudListState(
      'expenses',
      { q: 'Aluguel', status: 'open', extra: { tipoDespesaId: '10' }, sortKey: 'dataVencimento', sortDir: 'desc', page: 2, pageSize: 20 },
      4
    );

    TestBed.configureTestingModule({
      imports: [ExpenseFormPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 4, login: 'financeiro' }) } },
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

    const fixture = TestBed.createComponent(ExpenseFormPage);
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
      'return-down-back-outline': returnDownBackOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'list',
      'listPlanoContas',
      'listCentrosCusto',
      'getById',
      'create',
      'update'
    ]);
    apiSpy.list.and.returnValue(of([{ idTipoDespesa: 10, nome: 'Ocupação', status: 1 }]));
    apiSpy.listPlanoContas.and.returnValue(of([
      {
        idPlanoConta: 1,
        codigo: '3',
        nome: 'Despesas',
        tipoConta: 'DESPESA',
        natureza: 'DEBITO',
        classificacaoCusto: 'VARIAVEL',
        grupoDre: 'DESPESA_OPERACIONAL',
        ordemExibicao: 1,
        aceitaLancamento: false,
        sistemaPadrao: false,
        ativo: true
      },
      {
        idPlanoConta: 2,
        codigo: '3.1.01',
        nome: 'Aluguel',
        tipoConta: 'DESPESA',
        natureza: 'DEBITO',
        classificacaoCusto: 'FIXO',
        grupoDre: 'DESPESA_ADMINISTRATIVA',
        ordemExibicao: 2,
        aceitaLancamento: true,
        sistemaPadrao: false,
        ativo: true
      }
    ]));
    apiSpy.listCentrosCusto.and.returnValue(of([
      {
        idCentroCusto: 5,
        codigo: 'CC01',
        nome: 'Loja Matriz',
        tipoOperacional: 'LOJA',
        ativo: true
      }
    ]));
    apiSpy.create.and.returnValue(of({ idDespesa: 91, descricao: 'Aluguel Abril' } as Despesa));
    apiSpy.update.and.returnValue(of({ idDespesa: 12, descricao: 'Energia Editada' } as Despesa));
    apiSpy.getById.and.returnValue(of({
      idDespesa: 12,
      descricao: 'Energia Mensal',
      valor: 650,
      dataVencimento: '2026-04-25',
      dataCompetencia: '2026-04-01',
      dataEmissao: '2026-04-02',
      status: 1,
      tipoDespesaId: 10,
      planoContaId: 2,
      centroCustoId: 5
    } as Despesa));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('filtra plano de contas analiticas, valida obrigatorios e envia payload na criacao', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(component.accounts().map((c) => c.idPlanoConta)).toEqual([2]);
    expect(component.costCenters().length).toBe(1);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();

    component.form.patchValue({
      descricao: 'Aluguel Abril',
      valor: 3200,
      dataVencimento: '2026-04-20',
      tipoDespesaId: 10,
      planoContaId: 2,
      centroCustoId: 5
    });

    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    const payload = apiSpy.create.calls.mostRecent().args[1] as Partial<Despesa>;
    expect(payload.planoContaId).toBe(2);
    expect(payload.centroCustoId).toBe(5);
    expect(navSpy).toHaveBeenCalledWith(['/expenses'], {
      queryParams: { q: 'Aluguel', status: 'open', tipoDespesaId: '10' }
    });
  });

  it('bloqueia edicao quando despesa esta paga e preserva dados em falha da API', () => {
    const errEdit = setupForm('12');
    apiSpy.update.and.returnValue(throwError(() => ({
      status: 400,
      error: { detail: 'Valor inválido.', traceId: 'tr-exp-400', violations: ['valor: Valor deve ser positivo'] }
    })));
    errEdit.component.form.patchValue({ valor: 710 });
    errEdit.component.save(false);
    expect(errEdit.component.form.controls.valor.errors?.['server']).toBe('Valor deve ser positivo');
    expect(errEdit.component.form.controls.descricao.value).toBe('Energia Mensal');

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(of({
      idDespesa: 13,
      descricao: 'Conta Quitada',
      valor: 400,
      dataVencimento: '2026-04-01',
      dataPagamento: '2026-04-01',
      status: 1
    } as Despesa));
    const locked = setupForm('13');
    expect(locked.component.lockedRecord()).toBeTrue();
    expect(locked.component.form.disabled).toBeTrue();
    expect(locked.el.textContent).toContain('Lançamento fechado para edição');
  });
});
