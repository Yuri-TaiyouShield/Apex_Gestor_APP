import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  barcodeOutline,
  checkmarkCircleOutline,
  checkmarkDoneOutline,
  eyeOffOutline,
  flashOutline,
  layersOutline,
  lockClosedOutline,
  playOutline,
  shieldCheckmarkOutline,
  syncOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { ConferenciaResponse, SeparacaoLoteResponse } from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsConferencePage } from './logistics-conference.page';

describe('LogisticsConferencePage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleLote: SeparacaoLoteResponse = {
    id: 21,
    codigoLote: 'SEP-0021',
    tipoLote: 'INDIVIDUAL',
    modalidadeCanal: 'ENTREGA_DOMICILIO',
    status: 'AGUARDANDO_CONFERENCIA',
    prioridade: 2,
    separadorUsuarioId: 5,
    separadorNome: 'Marcos Separador',
    totalItens: 1,
    totalDivergenciasAbertas: 0,
    itens: [],
    divergencias: []
  };

  const blindConferencia: ConferenciaResponse = {
    id: 88,
    loteId: 21,
    codigoLote: 'SEP-0021',
    conferenteUsuarioId: 9,
    conferenteNome: 'Lucia Conferente',
    conferenciaCega: true,
    status: 'EM_CONFERENCIA',
    volumesEsperados: null,
    volumesConferidos: null,
    itens: [
      {
        id: 301,
        loteId: 21,
        produtoId: 10,
        codigoInterno: 'ARG-01',
        codigoBarras: '789001',
        descricaoProduto: 'Argamassa ACIII',
        unidadeMedida: 'SC',
        localizacaoCodigo: 'RUA-A-01',
        ordemPicking: 1,
        quantidadeSolicitada: null,
        quantidadeSeparada: null,
        quantidadeFaltante: null,
        quantidadeConferida: 0,
        fragil: false,
        status: 'SEPARADO',
        rateios: []
      }
    ],
    divergencias: []
  };

  const divergentConferencia: ConferenciaResponse = {
    ...blindConferencia,
    status: 'COM_DIVERGENCIA',
    divergencias: [
      {
        id: 500,
        loteId: 21,
        separacaoItemId: 301,
        conferenciaId: 88,
        produtoId: 10,
        descricaoProduto: 'Argamassa ACIII',
        tipoDivergencia: 'FALTA',
        quantidadeEsperada: 10,
        quantidadeEncontrada: 8,
        quantidadeDiferenca: -2,
        statusResolucao: 'PENDENTE',
        encaminhamento: 'ENTREGA_PARCIAL',
        motivo: 'Faltaram 2 sacos'
      }
    ]
  };

  beforeEach(() => {
    addIcons({
      'barcode-outline': barcodeOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'eye-off-outline': eyeOffOutline,
      'flash-outline': flashOutline,
      'layers-outline': layersOutline,
      'lock-closed-outline': lockClosedOutline,
      'play-outline': playOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarSeparacoes',
      'obterSeparacao',
      'obterConferenciaDoLote',
      'iniciarConferencia',
      'registrarConferencia',
      'aprovarDivergenciaSeparacao'
    ]);

    apiSpy.listarSeparacoes.and.callFake((query) => {
      if (query?.status === 'AGUARDANDO_CONFERENCIA') {
        return of({ content: [sampleLote], totalElements: 1, totalPages: 1, number: 0, size: 50 });
      }
      return of({ content: [], totalElements: 0, totalPages: 1, number: 0, size: 50 });
    });
    apiSpy.obterSeparacao.and.returnValue(of(sampleLote));
    apiSpy.obterConferenciaDoLote.and.returnValue(throwError(() => ({ status: 404 })));
    apiSpy.iniciarConferencia.and.returnValue(of(blindConferencia));
    apiSpy.registrarConferencia.and.returnValue(of(divergentConferencia));
    apiSpy.aprovarDivergenciaSeparacao.and.returnValue(
      of({ ...divergentConferencia.divergencias[0], statusResolucao: 'APROVADA', justificativaResolucao: 'Autorizado' })
    );

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);

    TestBed.configureTestingModule({
      imports: [LogisticsConferencePage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({ loteId: '21' }) } }
        },
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
  });

  it('trata erro 403 SOD_VIOLATION ao iniciar conferencia exibindo alerta explicito ao operador', () => {
    apiSpy.iniciarConferencia.and.returnValue(
      throwError(() => ({
        status: 403,
        error: { code: 'SOD_VIOLATION', detail: 'Segregacao de funcoes violada.' }
      }))
    );

    const fixture = TestBed.createComponent(LogisticsConferencePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.selectedLote()?.id).toBe(21);
    cmp.iniciarConferencia(sampleLote);
    fixture.detectChanges();

    expect(cmp.sodViolationMessage()).toContain('não pode executar a conferência');
    expect(toastSpy.danger).toHaveBeenCalled();
  });

  it('executa conferencia cega com bipagem HID, embalagem alternativa, marcacao de dano e aprovacao de divergencia', () => {
    const fixture = TestBed.createComponent(LogisticsConferencePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    cmp.initVolumesEsperados = 2;
    cmp.iniciarConferencia(sampleLote);
    fixture.detectChanges();

    expect(cmp.isBlindActive()).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('Modo Conferência Cega Ativo');
    expect(fixture.nativeElement.textContent).toContain('Oculto (Cega)');

    // Bipagem HID do SKU no lote + bipagem de embalagem alternativa
    cmp.scanBarcode = '789001';
    cmp.scanQty = 8;
    cmp.applyBarcodeScan();
    expect(cmp.getDraft(301).quantidadeConferida).toBe(8);

    cmp.scanBarcode = '789-CAIXA-12';
    cmp.scanQty = 1;
    cmp.applyBarcodeScan();
    expect(cmp.extraBarcodes().length).toBe(1);
    cmp.removeExtraBarcode(0);
    expect(cmp.extraBarcodes().length).toBe(0);

    // Registrar conferencia com dano e volumes
    cmp.getDraft(301).danificado = true;
    cmp.getDraft(301).motivoDivergencia = 'Saco rasgado';
    cmp.volumesConferidos = 2;
    cmp.registrarConferencia(blindConferencia);
    expect(apiSpy.registrarConferencia).toHaveBeenCalledWith(
      88,
      jasmine.objectContaining({
        volumesConferidos: 2,
        itens: [
          jasmine.objectContaining({
            separacaoItemId: 301,
            quantidadeConferida: 8,
            danificado: true,
            motivoDivergencia: 'Saco rasgado'
          })
        ]
      })
    );

    // Aprovar divergencia como Gerente
    expect(cmp.divergenciasAtuais().length).toBe(1);
    const div = cmp.divergenciasAtuais()[0];
    cmp.getApprovalDraft(div).justificativa = 'Aprovado envio parcial';
    cmp.aprovarDivergencia(div);
    expect(apiSpy.aprovarDivergenciaSeparacao).toHaveBeenCalledWith(
      500,
      jasmine.objectContaining({ justificativa: 'Aprovado envio parcial' })
    );

    // Verifica que ESTOQUISTA nao tem permissao de aprovacao de divergencia
    TestBed.inject(SessionService).setRoles(['ROLE_ESTOQUISTA']);
    expect(cmp.canApproveDivergence()).toBeFalse();

    // Verifica que busca nao expoe/filtra por codigoRetirada e tolera ausencia
    cmp.searchTerm.set('RET-SECRET');
    expect(cmp.filteredLotes().length).toBe(0);
    cmp.searchTerm.set('SEP-0021');
    expect(cmp.filteredLotes().length).toBe(1);

    cmp.goToPicking();
    expect(navSpy).toHaveBeenCalledWith(['/logistics/picking']);
  });
});
