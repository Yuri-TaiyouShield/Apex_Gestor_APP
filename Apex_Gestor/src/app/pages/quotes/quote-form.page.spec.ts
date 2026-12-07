import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { addOutline, checkmarkDoneOutline, returnDownBackOutline, trashOutline, warningOutline } from 'ionicons/icons';
import { of } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { QuotesApiService } from '../../core/api/quotes-api.service';
import { AuthService } from '../../core/auth.service';
import { Cliente, Produto } from '../../core/models';
import { OrcamentoComercial } from '../../core/models/commercial.models';
import { ToastService } from '../../core/ui/toast.service';
import { QuoteFormPage } from './quote-form.page';

describe('QuoteFormPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let quotesApiSpy: jasmine.SpyObj<QuotesApiService>;

  const products: Produto[] = [
    { idProduto: 11, descricao: 'Cabo 4mm', unidadeMedida: 'M', permiteFracionado: true, valorVenda: 12, quantidadeEstoque: 50, status: 1 }
  ];
  const clients: Cliente[] = [
    { idCliente: 4, nomeRazao: 'Eletrica Beta', cpfCnpj: '12345678000199', telefone: '11977776666' }
  ];
  const createdQuote: OrcamentoComercial = {
    id: 99,
    numeroOrcamento: 'ORC-00000099',
    clienteId: 4,
    clienteNome: 'Eletrica Beta',
    validade: '2026-12-31',
    valorBruto: 6,
    valorDesconto: 0,
    valorFrete: 0,
    valorLiquido: 6,
    status: 'RASCUNHO',
    itens: []
  };

  beforeEach(() => {
    addIcons({
      'add-outline': addOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'return-down-back-outline': returnDownBackOutline,
      'trash-outline': trashOutline,
      'warning-outline': warningOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list']);
    apiSpy.list.and.callFake((ep: string) => {
      if (ep === '/api/produtos') return of(products) as never;
      if (ep === '/api/clientes') return of(clients) as never;
      return of([]) as never;
    });

    quotesApiSpy = jasmine.createSpyObj<QuotesApiService>('QuotesApiService', ['getById', 'create', 'update']);
    quotesApiSpy.create.and.returnValue(of(createdQuote));
    quotesApiSpy.update.and.returnValue(of(createdQuote));

    TestBed.configureTestingModule({
      imports: [QuoteFormPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({})) } },
        { provide: ApexApiService, useValue: apiSpy },
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 3, login: 'vendedor' }) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } }
      ]
    });
  });

  it('supports fractional qty + unit editing, unsaved changes tracking, and creates quote', () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    const fixture = TestBed.createComponent(QuoteFormPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.hasUnsavedChanges()).toBeFalse();

    cmp.onClientSelected(4);
    cmp.selectedProductId = 11;
    cmp.addCatalogProduct();
    cmp.rows[0].quantidade = 0.5;
    cmp.markDirty();

    expect(cmp.hasUnsavedChanges()).toBeTrue();
    expect(cmp.totals().net).toBe(6);

    cmp.save();
    expect(quotesApiSpy.create).toHaveBeenCalledWith(
      jasmine.objectContaining({
        clienteId: 4,
        clienteNome: 'Eletrica Beta',
        itens: [jasmine.objectContaining({ produtoId: 11, quantidade: 0.5, unidadeMedida: 'M' })]
      })
    );
    expect(cmp.hasUnsavedChanges()).toBeFalse();
    expect(navSpy).toHaveBeenCalledWith(['/quotes', 99]);
  });
});
