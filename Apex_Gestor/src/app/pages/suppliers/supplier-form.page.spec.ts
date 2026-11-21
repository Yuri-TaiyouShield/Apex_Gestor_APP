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
import { Fornecedor } from '../../core/models';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { SupplierFormPage } from './supplier-form.page';

describe('SupplierFormPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupForm(idParam?: string) {
    sessionStorage.clear();
    saveCrudListState(
      'suppliers',
      { q: 'Planalto', status: 'active', extra: { uf: 'DF' }, sortKey: 'razaoSocial', sortDir: 'asc', page: 2, pageSize: 20 },
      5
    );

    TestBed.configureTestingModule({
      imports: [SupplierFormPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'gerente' }) } },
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

    const fixture = TestBed.createComponent(SupplierFormPage);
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

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'create', 'update']);
    apiSpy.create.and.returnValue(of({ idFornecedor: 41, razaoSocial: 'Distribuidora Planalto Ltda' } as Fornecedor));
    apiSpy.update.and.returnValue(of({ idFornecedor: 10, razaoSocial: 'Fornecedor Atualizado' } as Fornecedor));
    apiSpy.getById.and.returnValue(of({
      idFornecedor: 10,
      razaoSocial: 'Fornecedor Mascarado S.A.',
      nomeFantasia: 'Mascarado',
      cnpj: '***.***.0001-**',
      telefone: '(**) ****-9999',
      email: 'f***@fornecedor.com',
      dadosBancarios: '***PIX***',
      status: 1,
      dadosMascarados: true,
      endereco: { idEndereco: 8, cep: '70070-100', cidade: 'Brasília', uf: 'DF' }
    } as Fornecedor));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('valida campos obrigatorios, envia payload normalizado na criacao e retorna para listagem', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();
    expect(component.errorMessage()).toContain('campos obrigatórios');

    component.form.patchValue({
      razaoSocial: 'Distribuidora Planalto Ltda',
      nomeFantasia: 'Planalto',
      cnpj: '11.222.333/0001-81',
      telefone: '(61) 3344-5566',
      endereco: { cep: '70070-100', cidade: 'Brasília', uf: 'df' }
    });

    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    const payload = apiSpy.create.calls.mostRecent().args[1] as Partial<Fornecedor>;
    expect(payload.cnpj).toBe('11222333000181');
    expect(payload.endereco?.uf).toBe('DF');
    expect(toastSpy.success).toHaveBeenCalled();
    expect(navSpy).toHaveBeenCalledWith(['/suppliers'], {
      queryParams: { q: 'Planalto', status: 'active', uf: 'DF' }
    });
  });

  it('suporta Salvar e continuar e preserva dados quando backend retorna erro', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.form.patchValue({
      razaoSocial: 'Alfa Suprimentos',
      nomeFantasia: 'Alfa',
      cnpj: '11.222.333/0001-81',
      telefone: '(61) 3000-0000',
      endereco: { cep: '70070-100' }
    });

    component.save(true);
    expect(navSpy).not.toHaveBeenCalled();
    expect(component.form.controls.razaoSocial.value).toBe('');

    component.form.patchValue({
      razaoSocial: 'Beta Erro Ltda',
      nomeFantasia: 'Beta',
      cnpj: '11.222.333/0001-81',
      telefone: '(61) 3000-0000',
      endereco: { cep: '70070-100' }
    });

    apiSpy.create.and.returnValue(throwError(() => ({
      status: 400,
      error: {
        detail: 'Revise os campos destacados.',
        traceId: 'tr-sup-400',
        violations: ['cnpj: CNPJ já cadastrado']
      }
    })));

    component.save(false);
    expect(component.errorMessage()).toBe('Revise os campos destacados.');
    expect(component.errorTraceId()).toBe('tr-sup-400');
    expect(component.form.controls.cnpj.errors?.['server']).toBe('CNPJ já cadastrado');
    expect(component.form.controls.razaoSocial.value).toBe('Beta Erro Ltda');
  });

  it('bloqueia campos mascarados em edicao, confirma cancelamento dirty e envia atualizacao', async () => {
    const { component, el, router } = setupForm('10');
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/fornecedores', 10);
    expect(el.textContent).toContain('Dados sensíveis e bancários protegidos');
    expect(component.form.controls.cnpj.disabled).toBeTrue();
    expect(component.form.controls.dadosBancarios.disabled).toBeTrue();
    expect(component.form.controls.endereco.disabled).toBeTrue();

    component.form.patchValue({ situacaoFiscal: 'Lucro Real' });
    component.form.markAsDirty();

    dialogSpy.confirm.and.resolveTo(false);
    await component.cancel();
    expect(navSpy).not.toHaveBeenCalled();

    component.save(false);
    expect(apiSpy.update).toHaveBeenCalledWith('/api/fornecedores', 10, jasmine.any(Object));
    expect(navSpy).toHaveBeenCalledWith(['/suppliers'], {
      queryParams: { q: 'Planalto', status: 'active', uf: 'DF', page: '2' }
    });
  });
});
