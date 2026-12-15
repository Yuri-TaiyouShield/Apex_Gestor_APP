import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  bagCheckOutline,
  banOutline,
  barcodeOutline,
  carOutline,
  checkmarkCircleOutline,
  checkmarkDoneOutline,
  createOutline,
  downloadOutline,
  filterOutline,
  flashOutline,
  handRightOutline,
  layersOutline,
  locationOutline,
  playOutline,
  printOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  AgendamentoEntrega,
  SeparacaoFilaResumoResponse,
  SeparacaoLoteResponse
} from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsPickingPage } from './logistics-picking.page';

describe('LogisticsPickingPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let printSpy: jasmine.SpyObj<CommercialDocumentPrintService>;

  const sampleFilas: SeparacaoFilaResumoResponse[] = [
    { status: 'AGUARDANDO_LIBERACAO', total: 1, expressasRetirada: 0, entregasDomicilio: 1 },
    { status: 'AGUARDANDO_SEPARACAO', total: 3, expressasRetirada: 2, entregasDomicilio: 1 },
    { status: 'EM_SEPARACAO', total: 1, expressasRetirada: 1, entregasDomicilio: 0 },
    { status: 'SEPARACAO_PARCIAL', total: 0, expressasRetirada: 0, entregasDomicilio: 0 },
    { status: 'AGUARDANDO_CONFERENCIA', total: 1, expressasRetirada: 0, entregasDomicilio: 1 },
    { status: 'COM_DIVERGENCIA', total: 0, expressasRetirada: 0, entregasDomicilio: 0 },
    { status: 'SEPARACAO_CONCLUIDA', total: 1, expressasRetirada: 1, entregasDomicilio: 0 },
    { status: 'AGUARDANDO_ORDEM_ENTREGA', total: 0, expressasRetirada: 0, entregasDomicilio: 0 },
    { status: 'CANCELADA', total: 0, expressasRetirada: 0, entregasDomicilio: 0 }
  ];

  const sampleLote: SeparacaoLoteResponse = {
    id: 10,
    codigoLote: 'SEP-0010',
    tipoLote: 'AGRUPADA',
    modalidadeCanal: 'RETIRADA_EXPEDICAO',
    status: 'EM_SEPARACAO',
    prioridade: 1,
    separadorNome: 'Carlos',
    codigoRetirada: 'RET-7788',
    totalItens: 2,
    totalDivergenciasAbertas: 0,
    itens: [
      {
        id: 202,
        loteId: 10,
        produtoId: 20,
        codigoBarras: '789002',
        descricaoProduto: 'Porcelanato',
        unidadeMedida: 'CX',
        localizacaoCodigo: 'RUA-B-01',
        ordemPicking: 2,
        quantidadeSolicitada: 10,
        quantidadeSeparada: 0,
        quantidadeFaltante: 10,
        fragil: true,
        cuidadosEspeciais: 'Nao empilhar',
        status: 'PENDENTE',
        rateios: [
          { id: 1, agendamentoId: 1, agendamentoItemId: 11, numeroVenda: 'V-1', clienteNome: 'Ana', quantidadeRateada: 6 },
          { id: 2, agendamentoId: 2, agendamentoItemId: 12, numeroVenda: 'V-2', clienteNome: 'Bruno', quantidadeRateada: 4 }
        ]
      },
      {
        id: 201,
        loteId: 10,
        produtoId: 10,
        codigoBarras: '789001',
        descricaoProduto: 'Argamassa',
        unidadeMedida: 'SC',
        localizacaoCodigo: 'RUA-A-01',
        ordemPicking: 1,
        quantidadeSolicitada: 5,
        quantidadeSeparada: 5,
        quantidadeFaltante: 0,
        fragil: false,
        status: 'SEPARADO',
        rateios: []
      }
    ],
    divergencias: []
  };

  const sampleAgendamentos: AgendamentoEntrega[] = [
    {
      id: 1,
      vendaId: 100,
      numeroVenda: 'V-100',
      clienteId: 5,
      destinatarioNome: 'Obra Alpha',
      codigoAgendamento: 'AG-001',
      modalidade: 'RETIRADA_EXPEDICAO',
      status: 'AGENDADO',
      dataAgendada: '2026-12-13',
      itens: [{ produtoId: 10, descricaoProduto: 'Argamassa', unidadeMedida: 'SC', quantidadeSolicitada: 6 }]
    },
    {
      id: 2,
      vendaId: 101,
      numeroVenda: 'V-101',
      clienteId: 6,
      destinatarioNome: 'Obra Beta',
      codigoAgendamento: 'AG-002',
      modalidade: 'ENTREGA_DOMICILIO',
      status: 'AGENDADO',
      dataAgendada: '2026-12-13',
      itens: [{ produtoId: 10, descricaoProduto: 'Argamassa', unidadeMedida: 'SC', quantidadeSolicitada: 4 }]
    }
  ];

  beforeEach(() => {
    addIcons({
      'add-outline': addOutline,
      'bag-check-outline': bagCheckOutline,
      'ban-outline': banOutline,
      'barcode-outline': barcodeOutline,
      'car-outline': carOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'create-outline': createOutline,
      'download-outline': downloadOutline,
      'filter-outline': filterOutline,
      'flash-outline': flashOutline,
      'hand-right-outline': handRightOutline,
      'layers-outline': layersOutline,
      'location-outline': locationOutline,
      'play-outline': playOutline,
      'print-outline': printOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarFilasSeparacao',
      'listarSeparacoes',
      'obterSeparacao',
      'listarAgendamentos',
      'criarSeparacao',
      'liberarSeparacao',
      'iniciarSeparacao',
      'separarItem',
      'biparSeparacao',
      'finalizarSeparacao',
      'cancelarSeparacao',
      'entregarBalcaoSeparacao',
      'baixarPdfSeparacao'
    ]);
    apiSpy.listarFilasSeparacao.and.returnValue(of(sampleFilas));
    apiSpy.listarSeparacoes.and.returnValue(
      of({ content: [sampleLote], totalElements: 1, totalPages: 2, number: 0, size: 20 })
    );
    apiSpy.obterSeparacao.and.returnValue(of(sampleLote));
    apiSpy.listarAgendamentos.and.returnValue(of(sampleAgendamentos));
    apiSpy.criarSeparacao.and.returnValue(of(sampleLote));
    apiSpy.liberarSeparacao.and.returnValue(of({ ...sampleLote, status: 'AGUARDANDO_SEPARACAO' }));
    apiSpy.iniciarSeparacao.and.returnValue(of({ ...sampleLote, status: 'EM_SEPARACAO' }));
    apiSpy.separarItem.and.returnValue(of({ ...sampleLote, status: 'SEPARACAO_PARCIAL' }));
    apiSpy.biparSeparacao.and.returnValue(of(sampleLote));
    apiSpy.finalizarSeparacao.and.returnValue(of({ ...sampleLote, status: 'AGUARDANDO_CONFERENCIA' }));
    apiSpy.cancelarSeparacao.and.returnValue(of({ ...sampleLote, status: 'CANCELADA' }));
    apiSpy.entregarBalcaoSeparacao.and.returnValue(
      of({ ...sampleLote, status: 'SEPARACAO_CONCLUIDA', retiradaEntregueEm: '2026-12-13T15:00:00', retiradaRecebedorNome: 'Joao' })
    );
    apiSpy.baixarPdfSeparacao.and.returnValue(of(new Blob(['%PDF-1.4'], { type: 'application/pdf' })));

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);

    printSpy = jasmine.createSpyObj<CommercialDocumentPrintService>('CommercialDocumentPrintService', [
      'fromSeparacaoLote',
      'openPreview'
    ]);
    Object.assign(printSpy, {
      effectiveDocument: signal(null),
      selectedFormat: signal('A4'),
      secondCopy: signal(false),
      downloadingPdf: signal(false),
      pdfError: signal('')
    });
    printSpy.fromSeparacaoLote.and.returnValue({ kind: 'LISTA_SEPARACAO' } as never);

    TestBed.configureTestingModule({
      imports: [LogisticsPickingPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: CommercialDocumentPrintService, useValue: printSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
  });

  it('carrega as 8 filas, filtra por canal expresso e cria lote AGRUPADA com rateio consolidado', () => {
    const fixture = TestBed.createComponent(LogisticsPickingPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.totalAllQueues()).toBe(7);
    expect(cmp.totalExpressQueues()).toBe(4);
    expect(cmp.totalDeliveryQueues()).toBe(3);

    cmp.selectCanal('RETIRADA_EXPEDICAO');
    expect(cmp.queueCount('AGUARDANDO_SEPARACAO')).toBe(2);
    cmp.selectQueue('EM_SEPARACAO');
    expect(apiSpy.listarSeparacoes).toHaveBeenCalledWith(
      jasmine.objectContaining({ status: 'EM_SEPARACAO', modalidadeCanal: 'RETIRADA_EXPEDICAO' })
    );

    cmp.clearFilters();
    expect(cmp.filterStatus).toBe('');
    expect(cmp.filterCanal).toBe('');

    cmp.goPage(1);
    expect(cmp.page()).toBe(1);

    // Assistente de lote AGRUPADA
    cmp.toggleCreateWizard();
    cmp.wizardTipoLote = 'AGRUPADA';
    cmp.toggleAgendamentoSelection(sampleAgendamentos[0]);
    cmp.toggleAgendamentoSelection(sampleAgendamentos[1]);
    expect(cmp.wizardPrioridade).toBe(1);
    expect(cmp.consolidatedPreview().length).toBe(1);
    expect(cmp.consolidatedPreview()[0].quantidadeTotal).toBe(10);
    expect(cmp.consolidatedPreview()[0].rateios.length).toBe(2);

    cmp.createLote();
    expect(apiSpy.criarSeparacao).toHaveBeenCalledWith(
      jasmine.objectContaining({ agendamentoIds: [1, 2], tipoLote: 'AGRUPADA', prioridade: 1 })
    );
  });

  it('ordena itens por localizacao, nao vaza codigoRetirada, executa bipagem HID, cancelamento com/sem agendamento e entrega no balcao', () => {
    const fixture = TestBed.createComponent(LogisticsPickingPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    // Nao expoe codigoRetirada na listagem nem no detalhe (mesmo quando presente ou nulo)
    cmp.selectLote({ ...sampleLote, codigoRetirada: null });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('RET-7788');

    cmp.selectLote(sampleLote);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('RET-7788');
    expect(cmp.orderedItems().map((i) => i.id)).toEqual([201, 202]);

    // Bipagem HID
    cmp.scanCodigoBarras = '789002';
    cmp.scanQuantidade = 2;
    cmp.submitBarcodeScan(sampleLote);
    expect(apiSpy.biparSeparacao).toHaveBeenCalledWith(
      10,
      jasmine.objectContaining({ codigoBarras: '789002', quantidadeLida: 2 })
    );

    // Separacao parcial manual
    cmp.openItemEditor(sampleLote.itens[0]);
    cmp.itemQtySeparada = 6;
    cmp.itemMotivoDivergencia = 'Falta parcial na rua B';
    cmp.itemEncaminhamento = 'ENTREGA_PARCIAL';
    cmp.saveItemSeparacao(sampleLote, sampleLote.itens[0]);
    expect(apiSpy.separarItem).toHaveBeenCalledWith(
      10,
      202,
      jasmine.objectContaining({
        quantidadeSeparada: 6,
        motivoDivergencia: 'Falta parcial na rua B',
        encaminhamento: 'ENTREGA_PARCIAL'
      })
    );

    // Transicoes de lote + PDF/Print + Conferencia
    cmp.liberarLote(sampleLote);
    expect(apiSpy.liberarSeparacao).toHaveBeenCalledWith(10);
    cmp.iniciarLote(sampleLote);
    expect(apiSpy.iniciarSeparacao).toHaveBeenCalledWith(10);
    cmp.finalizarLote(sampleLote);
    expect(apiSpy.finalizarSeparacao).toHaveBeenCalledWith(10, {});
    cmp.openPrintPreview(sampleLote);
    expect(printSpy.fromSeparacaoLote).toHaveBeenCalled();
    expect(printSpy.openPreview).toHaveBeenCalled();
    cmp.downloadPickingPdf(sampleLote);
    expect(apiSpy.baixarPdfSeparacao).toHaveBeenCalledWith(10);
    cmp.goToConference(10);
    expect(navSpy).toHaveBeenCalledWith(['/logistics/conference'], { queryParams: { loteId: 10 } });

    // Cancelamento mantendo agendamento (checkbox desmarcado)
    cmp.toggleCancelPanel();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('permanecem ativos para nova separação');
    cmp.cancelMotivo = 'Refazer onda';
    cmp.cancelAlsoAgendamento = false;
    cmp.confirmarCancelamentoLote(sampleLote);
    expect(apiSpy.cancelarSeparacao).toHaveBeenCalledWith(10, {
      motivo: 'Refazer onda',
      cancelarAgendamento: false
    });

    // Cancelamento tambem do agendamento e liberacao de reservas (checkbox marcado)
    cmp.selectLote(sampleLote);
    cmp.toggleCancelPanel();
    cmp.cancelMotivo = 'Cliente desistiu';
    cmp.cancelAlsoAgendamento = true;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('liberando as reservas e a custódia');
    cmp.confirmarCancelamentoLote(sampleLote);
    expect(apiSpy.cancelarSeparacao).toHaveBeenCalledWith(10, {
      motivo: 'Cliente desistiu',
      cancelarAgendamento: true
    });

    // Entrega no Balcao de Expedicao (operador digita/bipa codigo fornecido pelo cliente)
    const readyLote: SeparacaoLoteResponse = { ...sampleLote, codigoRetirada: null, status: 'SEPARACAO_CONCLUIDA' };
    expect(cmp.canShowCounterPickup(readyLote)).toBeTrue();
    cmp.balcaoCodigoRetirada = 'RET-7788';
    cmp.balcaoRecebedorNome = 'Joao da Obra';
    cmp.balcaoRecebedorDocumento = '12345678900';
    cmp.confirmarEntregaBalcao(readyLote);
    expect(apiSpy.entregarBalcaoSeparacao).toHaveBeenCalledWith(
      10,
      jasmine.objectContaining({ codigoRetirada: 'RET-7788', recebedorNome: 'Joao da Obra' })
    );

    // Erro na bipagem exibe resumo
    apiSpy.biparSeparacao.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'EAN invalido' } })));
    cmp.scanCodigoBarras = '0000';
    cmp.submitBarcodeScan(sampleLote);
    expect(cmp.errorMessages()).toContain('EAN invalido');
  });
});
