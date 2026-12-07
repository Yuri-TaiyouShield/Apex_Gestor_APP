import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { addOutline, checkmarkDoneOutline, returnDownBackOutline, trashOutline, warningOutline } from 'ionicons/icons';
import { of, throwError } from 'rxjs';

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

  it('supports manual rows, row removal, totals with freight/discounts, save error, and edit mode with non-editable status', () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    const fixture = TestBed.createComponent(QuoteFormPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    // Add manual row, adjust unit to UN vs KG, remove row
    cmp.addManualRow();
    expect(cmp.rows.length).toBe(1);
    expect(cmp.rowQtyStep(cmp.rows[0])).toBe(1);
    cmp.rows[0].unidadeMedida = 'KG';
    expect(cmp.rowQtyStep(cmp.rows[0])).toBe(0.001);
    cmp.rows[0].descricaoItem = 'Item Manual';
    cmp.rows[0].quantidade = 2;
    cmp.rows[0].valorUnitario = 50;
    cmp.rows[0].descontoPercentual = 10;
    cmp.descontoGeralPct = 10;
    cmp.valorFrete = 15;
    expect(cmp.totals().gross).toBe(100);
    expect(cmp.totals().net).toBe(96);

    cmp.addManualRow();
    expect(cmp.rows.length).toBe(2);
    cmp.removeRow(cmp.rows[1].localId);
    expect(cmp.rows.length).toBe(1);

    // Save error branch
    quotesApiSpy.create.and.returnValue(throwError(() => ({ status: 422, error: { detail: 'Erro ao salvar' } })));
    cmp.save();
    expect(cmp.errorMessage()).toBe('Erro ao salvar');

    cmp.cancel();
    expect(navSpy).toHaveBeenCalledWith(['/quotes']);

    // Edit mode with editable quote then non-editable CONVERTIDO quote
    TestBed.resetTestingModule();
    quotesApiSpy.getById.and.returnValue(of({
      ...createdQuote,
      id: 25,
      status: 'ENVIADO',
      itens: [
        { id: 1, produtoId: 11, descricaoItem: 'Cabo 4mm', unidadeMedida: 'M', quantidade: 2, valorUnitario: 12, descontoPercentual: 0, valorTotal: 24 }
      ]
    }));
    TestBed.configureTestingModule({
      imports: [QuoteFormPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '25' })) } },
        { provide: ApexApiService, useValue: apiSpy },
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 3, login: 'vendedor' }) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } }
      ]
    });
    const editRouter = TestBed.inject(Router);
    const editNavSpy = spyOn(editRouter, 'navigate').and.resolveTo(true);
    const editFixture = TestBed.createComponent(QuoteFormPage);
    editFixture.detectChanges();
    const editCmp = editFixture.componentInstance;

    expect(editCmp.isEdit()).toBeTrue();
    expect(editCmp.nonEditableReason()).toBe('');
    editCmp.save();
    expect(quotesApiSpy.update).toHaveBeenCalledWith(25, jasmine.any(Object));
    editCmp.cancel();
    expect(editNavSpy).toHaveBeenCalledWith(['/quotes', 99]);

    // Non-editable quote
    quotesApiSpy.getById.and.returnValue(of({ ...createdQuote, id: 26, status: 'CONVERTIDO', itens: [] }));
    editCmp.loadInitialData();
    expect(editCmp.nonEditableReason()).toContain('CONVERTIDO');

    // Error loading quote
    quotesApiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Nao encontrado' } })));
    editCmp.loadInitialData();
    expect(editCmp.errorMessage()).toBe('Nao encontrado');
  });
});
