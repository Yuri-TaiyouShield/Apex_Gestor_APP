import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  AgendamentoEntrega,
  OrdemEntregaResponse,
  SeparacaoLoteResponse
} from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsOrdersPage } from './logistics-orders.page';

describe('LogisticsOrdersPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let printSpy: jasmine.SpyObj<CommercialDocumentPrintService>;

  const sampleOrder: OrdemEntregaResponse = {
    id: 501,
    numeroOrdem: 'OE-000501',
    qrToken: 'QR-OE-501',
    vendaId: 10,
    vendaIds: [10, 11],
    clienteId: 2,
    clienteNome: 'Obra Alpha Ltda',
    destinatarioNome: 'Joao Engenheiro',
    destinatarioTelefone: '11999990000',
    enderecoEntregaResumo: 'Av. Paulista, 1000',
    enderecoReferencia: 'Portao 3',
    janelaId: 1,
    janelaNome: 'Manha',
    status: 'AGUARDANDO_CARREGAMENTO',
    pesoTotalKg: 250,
    volumeTotalM3: 1.8,
    quantidadeVolumes: 3,
    valorFrete: 185.5,
    dataProgramada: '2026-12-18',
    reimpressoesCount: 1,
    emitidaEm: '2026-12-14T10:00:00',
    itens: [
      {
        id: 1,
        vendaId: 10,
        numeroVenda: 'V-10',
        produtoId: 9,
        descricaoProduto: 'Porcelanato 60x60',
        codigoBarras: '789001',
        unidadeMedida: 'CX',
        quantidadeProgramada: 10,
        quantidadeCarregada: 0,
        quantidadeEntregue: 0,
        quantidadeRetornada: 0,
        fragil: true
      }
    ],
    volumes: [
      {
        id: 80,
        codigoVolume: 'VOL-01',
        etiquetaCodigo: 'ETQ-01',
        numeroSequencia: 1,
        totalVolumes: 3,
        pesoKg: 80,
        volumeM3: 0.6,
        descricao: 'Caixa 1',
        carregado: false
      }
    ],
    documentos: [
      {
        id: 90,
        tipoDocumento: 'NFE',
        numeroDocumento: 'NF-9988',
        chaveAcesso: '35261200000000000000550010000099881000000010'
      }
    ],
    impactoAlteracao: null
  };

  const sampleAgendamentos: AgendamentoEntrega[] = [
    {
      id: 1,
      vendaId: 10,
      numeroVenda: 'V-10',
      clienteId: 2,
      destinatarioNome: 'Obra Alpha',
      enderecoResumo: 'Av. Paulista, 1000',
      codigoAgendamento: 'AG-01',
      modalidade: 'ENTREGA_DOMICILIO',
      status: 'AGENDADO',
      dataAgendada: '2026-12-18',
      itens: []
    },
    {
      id: 2,
      vendaId: 11,
      numeroVenda: 'V-11',
      clienteId: 2,
      destinatarioNome: 'Obra Alpha',
      enderecoResumo: 'Av. Paulista, 1000',
      codigoAgendamento: 'AG-02',
      modalidade: 'ENTREGA_DOMICILIO',
      status: 'AGENDADO',
      dataAgendada: '2026-12-18',
      itens: []
    },
    {
      id: 3,
      vendaId: 12,
      numeroVenda: 'V-12',
      clienteId: 99,
      destinatarioNome: 'Outro Cliente',
      enderecoResumo: 'Rua B, 20',
      codigoAgendamento: 'AG-03',
      modalidade: 'ENTREGA_DOMICILIO',
      status: 'AGENDADO',
      dataAgendada: '2026-12-18',
      itens: []
    }
  ];

  const sampleSeparacao: SeparacaoLoteResponse = {
    id: 30,
    codigoLote: 'SEP-0030',
    tipoLote: 'INDIVIDUAL',
    modalidadeCanal: 'ENTREGA_DOMICILIO',
    status: 'SEPARACAO_CONCLUIDA',
    prioridade: 2,
    totalItens: 1,
    totalDivergenciasAbertas: 0,
    itens: [],
    divergencias: []
  };

  beforeEach(() => {
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarOrdensEntrega',
      'obterOrdemEntrega',
      'obterOrdemEntregaPorQr',
      'gerarOrdemEntrega',
      'gerarVolumesOrdem',
      'adicionarVolumeOrdem',
      'removerVolumeOrdem',
      'vincularDocumentoOrdem',
      'removerDocumentoOrdem',
      'reagendarDestinoOrdem',
      'cancelarOrdemEntrega',
      'baixarPdfOrdemEntrega',
      'listarAgendamentos',
      'listarSeparacoes',
      'listJanelas',
      'listRegioes',
      'listRotas'
    ]);

    apiSpy.listarOrdensEntrega.and.returnValue(
      of({ content: [sampleOrder], totalElements: 1, totalPages: 2, number: 0, size: 20 })
    );
    apiSpy.obterOrdemEntrega.and.returnValue(of(sampleOrder));
    apiSpy.obterOrdemEntregaPorQr.and.returnValue(of(sampleOrder));
    apiSpy.gerarOrdemEntrega.and.returnValue(of(sampleOrder));
    apiSpy.gerarVolumesOrdem.and.returnValue(of(sampleOrder));
    apiSpy.adicionarVolumeOrdem.and.returnValue(of(sampleOrder));
    apiSpy.removerVolumeOrdem.and.returnValue(of({ ...sampleOrder, volumes: [] }));
    apiSpy.vincularDocumentoOrdem.and.returnValue(of(sampleOrder));
    apiSpy.removerDocumentoOrdem.and.returnValue(of({ ...sampleOrder, documentos: [] }));
    apiSpy.reagendarDestinoOrdem.and.returnValue(
      of({
        ...sampleOrder,
        impactoAlteracao: {
          emCargaAtiva: true,
          cargaId: 701,
          numeroRomaneio: 'ROM-701',
          emTransito: false,
          requerReplanejamentoCarga: true,
          mensagemImpacto: 'Ordem vinculada a carga ativa.'
        }
      })
    );
    apiSpy.cancelarOrdemEntrega.and.returnValue(of({ ...sampleOrder, status: 'CANCELADA' }));
    apiSpy.baixarPdfOrdemEntrega.and.returnValue(of(new Blob(['%PDF-1.4'], { type: 'application/pdf' })));
    apiSpy.listarAgendamentos.and.returnValue(of(sampleAgendamentos));
    apiSpy.listarSeparacoes.and.returnValue(
      of({ content: [sampleSeparacao], totalElements: 1, totalPages: 1, number: 0, size: 50 })
    );
    apiSpy.listJanelas.and.returnValue(of([]));
    apiSpy.listRegioes.and.returnValue(of([]));
    apiSpy.listRotas.and.returnValue(of([]));

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    printSpy = jasmine.createSpyObj<CommercialDocumentPrintService>('CommercialDocumentPrintService', [
      'fromOrdemEntrega',
      'openPreview'
    ]);
    Object.assign(printSpy, {
      effectiveDocument: signal(null),
      selectedFormat: signal('A4'),
      secondCopy: signal(false),
      downloadingPdf: signal(false),
      pdfError: signal('')
    });
    printSpy.fromOrdemEntrega.and.returnValue({ kind: 'ORDEM_ENTREGA', hideFinancialValues: true } as never);

    TestBed.configureTestingModule({
      imports: [LogisticsOrdersPage],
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

  it('lista ordens, filtra, pagina, consulta por QR e emite ordem multi-pedido ou por separacao', () => {
    const fixture = TestBed.createComponent(LogisticsOrdersPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.orders().length).toBe(1);
    expect(cmp.waitingLoadCount()).toBe(1);
    expect(cmp.totalPageVolumes()).toBe(3);

    cmp.filterStatus = 'AGUARDANDO_CARREGAMENTO';
    cmp.filterQ = 'OE-000501';
    cmp.applyFilters();
    expect(apiSpy.listarOrdensEntrega).toHaveBeenCalledWith(
      jasmine.objectContaining({ status: 'AGUARDANDO_CARREGAMENTO', q: 'OE-000501', page: 0 })
    );

    cmp.goPage(1);
    expect(cmp.page()).toBe(1);
    cmp.clearFilters();
    expect(cmp.filterStatus).toBe('');

    // QR Lookup
    cmp.qrTokenInput = 'QR-OE-501';
    cmp.lookupByQr();
    expect(apiSpy.obterOrdemEntregaPorQr).toHaveBeenCalledWith('QR-OE-501');
    expect(cmp.selectedOrder()?.id).toBe(501);

    // Wizard multi-pedido + guard de clientes diferentes
    cmp.toggleWizard();
    cmp.toggleAgendamento(sampleAgendamentos[0]);
    cmp.toggleAgendamento(sampleAgendamentos[2]);
    expect(cmp.hasDifferentClientsSelected()).toBeTrue();

    // Remove cliente diferente e adiciona segundo pedido do mesmo cliente
    cmp.toggleAgendamento(sampleAgendamentos[2]);
    cmp.toggleAgendamento(sampleAgendamentos[1]);
    expect(cmp.hasDifferentClientsSelected()).toBeFalse();
    cmp.emitirOrdem();
    expect(apiSpy.gerarOrdemEntrega).toHaveBeenCalledWith(
      jasmine.objectContaining({ agendamentoIds: [1, 2] })
    );

    // Emissao por separacao
    cmp.toggleWizard();
    cmp.setWizardMode('SEPARACAO');
    cmp.wizardSeparacaoLoteId = 30;
    cmp.emitirOrdem();
    expect(apiSpy.gerarOrdemEntrega).toHaveBeenCalledWith(
      jasmine.objectContaining({ separacaoLoteId: 30 })
    );
  });

  it('gerencia volumes, documentos, reagendamento pos-ordem com alerta de impacto, cancelamento e impressao sem valores financeiros', () => {
    const fixture = TestBed.createComponent(LogisticsOrdersPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    cmp.selectOrder(sampleOrder);
    fixture.detectChanges();
    // Nao exibe valor financeiro (valorFrete = 185.5) na tela operacional
    expect(fixture.nativeElement.textContent).not.toContain('185,50');
    expect(fixture.nativeElement.textContent).not.toContain('185.5');

    // Volumes
    cmp.genVolumesQty = 3;
    cmp.genVolumesDesc = 'Caixa';
    cmp.gerarVolumes(sampleOrder);
    expect(apiSpy.gerarVolumesOrdem).toHaveBeenCalledWith(501, { quantidadeVolumes: 3, descricaoPadrao: 'Caixa' });

    cmp.newVolPesoKg = 15;
    cmp.newVolVolumeM3 = 0.2;
    cmp.newVolDescricao = 'Avulso';
    cmp.adicionarVolume(sampleOrder);
    expect(apiSpy.adicionarVolumeOrdem).toHaveBeenCalledWith(
      501,
      jasmine.objectContaining({ pesoKg: 15, volumeM3: 0.2, descricao: 'Avulso' })
    );

    cmp.removerVolume(sampleOrder, 80);
    expect(apiSpy.removerVolumeOrdem).toHaveBeenCalledWith(501, 80);

    // Documentos
    cmp.docTipo = 'DANFE';
    cmp.docNumero = 'DANFE-123';
    cmp.vincularDocumento(sampleOrder);
    expect(apiSpy.vincularDocumentoOrdem).toHaveBeenCalledWith(
      501,
      jasmine.objectContaining({ tipoDocumento: 'DANFE', numeroDocumento: 'DANFE-123' })
    );

    cmp.removerDocumento(sampleOrder, 90);
    expect(apiSpy.removerDocumentoOrdem).toHaveBeenCalledWith(501, 90);

    // Reagendar destino + alerta de impacto
    cmp.toggleReschedulePanel(sampleOrder);
    cmp.reagDataProgramada = '2026-12-22';
    cmp.reagMotivo = 'Mudanca de obra autorizada';
    cmp.confirmarReagendamentoDestino(sampleOrder);
    expect(apiSpy.reagendarDestinoOrdem).toHaveBeenCalledWith(
      501,
      jasmine.objectContaining({ novaDataProgramada: '2026-12-22', motivo: 'Mudanca de obra autorizada' })
    );
    expect(cmp.selectedOrder()?.impactoAlteracao?.requerReplanejamentoCarga).toBeTrue();
    expect(toastSpy.warning).toHaveBeenCalled();

    // Impressao e PDF
    cmp.openPrintPreview(sampleOrder);
    expect(printSpy.fromOrdemEntrega).toHaveBeenCalled();
    expect(printSpy.openPreview).toHaveBeenCalled();
    cmp.downloadOrderPdf(sampleOrder);
    expect(apiSpy.baixarPdfOrdemEntrega).toHaveBeenCalledWith(501);

    // Cancelar e navegar
    cmp.toggleCancelPanel();
    cmp.cancelMotivo = 'Pedido cancelado pelo cliente';
    cmp.confirmarCancelamento(sampleOrder);
    expect(apiSpy.cancelarOrdemEntrega).toHaveBeenCalledWith(501, { motivo: 'Pedido cancelado pelo cliente' });

    cmp.goToLoads();
    expect(navSpy).toHaveBeenCalledWith(['/logistics/loads']);

    // Erro na consulta QR
    apiSpy.obterOrdemEntregaPorQr.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'QR invalido' } })));
    cmp.qrTokenInput = 'INVALIDO';
    cmp.lookupByQr();
    expect(cmp.errorMessages()).toContain('QR invalido');
  });
});
