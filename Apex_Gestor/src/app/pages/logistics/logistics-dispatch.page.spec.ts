import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import { CargaResponse, ChecklistSaidaResponse } from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsDispatchPage } from './logistics-dispatch.page';

describe('LogisticsDispatchPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let printSpy: jasmine.SpyObj<CommercialDocumentPrintService>;

  const sampleCarga: CargaResponse = {
    id: 701,
    numeroRomaneio: 'ROM-000701',
    codigoManifesto: 'MAN-701',
    status: 'EM_CARREGAMENTO',
    veiculoId: 1,
    veiculoPlaca: 'ABC1D23',
    veiculoModelo: 'HR Hyundai',
    motoristaId: 2,
    motoristaNome: 'Carlos Motorista',
    motoristaCnh: '12345678900',
    rotaNome: 'Rota Sul',
    dataProgramada: '2026-12-18',
    capacidade: {
      pesoTotalKg: 800,
      capacidadePesoUtilKg: 1500,
      ocupacaoPesoPct: 53.3,
      volumeTotalM3: 4,
      capacidadeVolumeM3: 10,
      ocupacaoVolumePct: 40,
      volumesTotais: 8,
      capacidadeVolumesMax: 20,
      sobrecargaDetectada: false,
      sobrecargaAutorizada: false
    },
    reimpressoesCount: 1,
    ajudantes: [{ id: 1, ajudanteId: 5, nome: 'Pedro' }],
    paradas: [
      {
        id: 1,
        ordemEntregaId: 501,
        numeroOrdem: 'OE-501',
        statusOrdem: 'AGUARDANDO_CARREGAMENTO',
        sequenciaEntregaFifo: 1,
        ordemCarregamentoLifo: 2,
        clienteNome: 'Cliente A',
        enderecoResumo: 'Rua A',
        prioridade: 1,
        statusParada: 'PENDENTE',
        carregada: false,
        pesoTotalKg: 300,
        volumeTotalM3: 1.5,
        quantidadeVolumes: 3,
        vendaIds: [10]
      },
      {
        id: 2,
        ordemEntregaId: 502,
        numeroOrdem: 'OE-502',
        statusOrdem: 'AGUARDANDO_CARREGAMENTO',
        sequenciaEntregaFifo: 2,
        ordemCarregamentoLifo: 1,
        clienteNome: 'Cliente B',
        enderecoResumo: 'Rua B',
        prioridade: 2,
        statusParada: 'EM_CARREGAMENTO',
        carregada: false,
        pesoTotalKg: 500,
        volumeTotalM3: 2.5,
        quantidadeVolumes: 5,
        vendaIds: [11]
      }
    ],
    registrosCarregamento: [
      {
        id: 1,
        ordemEntregaId: 502,
        codigoBarrasLido: 'ETQ-502-1',
        quantidadeCarregada: 1,
        concluidoEm: '2026-12-18T08:05:00'
      }
    ]
  };

  const checklist9Pending: ChecklistSaidaResponse = {
    cargaId: 701,
    numeroRomaneio: 'ROM-000701',
    statusCarga: 'EM_CARREGAMENTO',
    aptoParaSaida: false,
    itens: Array.from({ length: 9 }, (_, i) => ({
      codigo: i + 1,
      chave: `CHK_${i + 1}`,
      descricao: `Validacao obrigatoria ${i + 1}`,
      aprovado: i < 8,
      detalhe: i < 8 ? 'OK' : 'Carregamento pendente'
    }))
  };

  const checklist9Ready: ChecklistSaidaResponse = {
    cargaId: 701,
    numeroRomaneio: 'ROM-000701',
    statusCarga: 'CARREGADA',
    aptoParaSaida: true,
    itens: Array.from({ length: 9 }, (_, i) => ({
      codigo: i + 1,
      chave: `CHK_${i + 1}`,
      descricao: `Validacao obrigatoria ${i + 1}`,
      aprovado: true,
      detalhe: 'OK'
    }))
  };

  beforeEach(() => {
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarCargas',
      'obterCarga',
      'avaliarChecklistSaida',
      'iniciarCarregamentoCarga',
      'registrarCarregamentoCarga',
      'finalizarCarregamentoCarga',
      'autorizarSaidaCarga'
    ]);

    apiSpy.listarCargas.and.returnValue(
      of({ content: [sampleCarga], totalElements: 1, totalPages: 1, number: 0, size: 50 })
    );
    apiSpy.obterCarga.and.returnValue(of(sampleCarga));
    apiSpy.avaliarChecklistSaida.and.returnValue(of(checklist9Pending));
    apiSpy.iniciarCarregamentoCarga.and.returnValue(of({ ...sampleCarga, status: 'EM_CARREGAMENTO' }));
    apiSpy.registrarCarregamentoCarga.and.returnValue(of(sampleCarga));
    apiSpy.finalizarCarregamentoCarga.and.returnValue(of({ ...sampleCarga, status: 'CARREGADA' }));
    apiSpy.autorizarSaidaCarga.and.returnValue(
      of({ ...sampleCarga, status: 'EM_TRANSITO', saidaEm: '2026-12-18T08:30:00' })
    );

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    printSpy = jasmine.createSpyObj<CommercialDocumentPrintService>('CommercialDocumentPrintService', [
      'fromRelatorioCarregamento',
      'fromRomaneio',
      'openPreview'
    ]);
    Object.assign(printSpy, {
      effectiveDocument: signal(null),
      selectedFormat: signal('A4'),
      secondCopy: signal(false),
      downloadingPdf: signal(false),
      pdfError: signal('')
    });
    printSpy.fromRelatorioCarregamento.and.returnValue({ kind: 'RELATORIO_CARREGAMENTO', hideFinancialValues: true } as never);
    printSpy.fromRomaneio.and.returnValue({ kind: 'ROMANEIO', hideFinancialValues: true } as never);

    TestBed.configureTestingModule({
      imports: [LogisticsDispatchPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({ cargaId: '701' }) } }
        },
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: CommercialDocumentPrintService, useValue: printSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_DESPACHANTE']);
  });

  it('auto-seleciona cargaId da rota, exibe checklist de 9 validacoes e ordena paradas em LIFO', () => {
    const fixture = TestBed.createComponent(LogisticsDispatchPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.selectedCarga()?.id).toBe(701);
    expect(apiSpy.avaliarChecklistSaida).toHaveBeenCalledWith(701);
    expect(cmp.checklistTotalCount()).toBe(9);
    expect(cmp.checklistApprovedCount()).toBe(8);
    expect(cmp.stopsLifo().map((p) => p.ordemEntregaId)).toEqual([502, 501]);
    expect(cmp.canExecuteDispatchNow(sampleCarga)).toBeFalse();
  });

  it('executa inicio, bipagem HID, registro por ordem/volume/item, finalizacao e autorizacao de saida DISPATCH_AUTHORIZE', () => {
    const fixture = TestBed.createComponent(LogisticsDispatchPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    // Iniciar carregamento
    cmp.iniciarCarregamento({ ...sampleCarga, status: 'PLANEJADA' });
    expect(apiSpy.iniciarCarregamentoCarga).toHaveBeenCalledWith(701);

    // Bipagem HID
    cmp.setInputMode('HID');
    cmp.scanBarcode = 'ETQ-502-2';
    cmp.submitLoadingRecord(sampleCarga);
    expect(apiSpy.registrarCarregamentoCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({ codigoBarrasLido: 'ETQ-502-2' })
    );

    // Modo ORDEM
    cmp.setInputMode('ORDEM');
    cmp.scanOrdemId = 502;
    cmp.submitLoadingRecord(sampleCarga);
    expect(apiSpy.registrarCarregamentoCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({ ordemEntregaId: 502, carregarOrdemCompleta: true })
    );

    // Modo VOLUME
    cmp.setInputMode('VOLUME');
    cmp.scanOrdemId = 502;
    cmp.scanVolumeId = 88;
    cmp.submitLoadingRecord(sampleCarga);
    expect(apiSpy.registrarCarregamentoCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({ ordemEntregaId: 502, volumeId: 88 })
    );

    // Modo ITEM
    cmp.setInputMode('ITEM');
    cmp.scanOrdemId = 501;
    cmp.scanProdutoId = 9;
    cmp.scanQuantidade = 4;
    cmp.submitLoadingRecord(sampleCarga);
    expect(apiSpy.registrarCarregamentoCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({ ordemEntregaId: 501, produtoId: 9, quantidadeCarregada: 4 })
    );

    // Quick load
    cmp.quickLoadOrder(sampleCarga, sampleCarga.paradas[0]);
    expect(apiSpy.registrarCarregamentoCarga).toHaveBeenCalledWith(
      701,
      { ordemEntregaId: 501, carregarOrdemCompleta: true }
    );

    // Finalizar -> Checklist fica 9/9 aprovado -> Autorizar Saida
    apiSpy.avaliarChecklistSaida.and.returnValue(of(checklist9Ready));
    cmp.finishConfirmarPendentes = true;
    cmp.finishObservacao = 'Doca 1';
    cmp.finalizarCarregamento(sampleCarga);
    expect(apiSpy.finalizarCarregamentoCarga).toHaveBeenCalledWith(701, {
      confirmarPendentes: true,
      observacao: 'Doca 1'
    });

    const loadedCarga = cmp.selectedCarga()!;
    expect(loadedCarga.status).toBe('CARREGADA');
    expect(cmp.canExecuteDispatchNow(loadedCarga)).toBeTrue();

    // Conferente nao pode autorizar saida (somente DISPATCH_AUTHORIZE)
    const session = TestBed.inject(SessionService);
    session.setRoles(['ROLE_CONFERENTE']);
    expect(cmp.canConfirmLoading()).toBeTrue();
    expect(cmp.canAuthorizeDispatch()).toBeFalse();
    expect(cmp.canExecuteDispatchNow(loadedCarga)).toBeFalse();

    // Despachante autoriza saida
    session.setRoles(['ROLE_DESPACHANTE']);
    cmp.dispatchObservacao = 'Lacre #99';
    cmp.autorizarSaida(loadedCarga);
    expect(apiSpy.autorizarSaidaCarga).toHaveBeenCalledWith(701, { observacao: 'Lacre #99' });
    expect(cmp.selectedCarga()?.status).toBe('EM_TRANSITO');

    // Previews, tabs, navegacao e tratamento de erro
    cmp.openLifoPreview(loadedCarga);
    cmp.openRomaneioPreview(loadedCarga);
    expect(printSpy.fromRelatorioCarregamento).toHaveBeenCalled();
    expect(printSpy.fromRomaneio).toHaveBeenCalled();

    cmp.selectStatusTab('CARREGADA');
    expect(apiSpy.listarCargas).toHaveBeenCalledWith(jasmine.objectContaining({ status: 'CARREGADA' }));
    cmp.goToLoads();
    expect(navSpy).toHaveBeenCalledWith(['/logistics/loads']);

    apiSpy.iniciarCarregamentoCarga.and.returnValue(
      throwError(() => ({ status: 409, error: { detail: 'Carga ja iniciada' } }))
    );
    cmp.iniciarCarregamento({ ...sampleCarga, status: 'PLANEJADA' });
    expect(cmp.errorMessages()).toContain('Carga ja iniciada');
  });
});
