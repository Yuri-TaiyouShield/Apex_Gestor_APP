import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  CargaResponse,
  OrdemEntregaResponse,
  RomaneioConsolidadoClientesResponse
} from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsLoadsPage } from './logistics-loads.page';

describe('LogisticsLoadsPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let printSpy: jasmine.SpyObj<CommercialDocumentPrintService>;

  const sampleCarga: CargaResponse = {
    id: 701,
    numeroRomaneio: 'ROM-000701',
    codigoManifesto: 'MAN-701',
    status: 'PLANEJADA',
    veiculoId: 1,
    veiculoPlaca: 'ABC1D23',
    veiculoModelo: 'HR Hyundai',
    motoristaId: 2,
    motoristaNome: 'Carlos Motorista',
    motoristaCnh: '12345678900',
    rotaId: 3,
    rotaNome: 'Rota Sul',
    regiaoId: 4,
    regiaoNome: 'Zona Sul',
    dataProgramada: '2026-12-18',
    horarioPrevistoSaida: '08:00',
    capacidade: {
      pesoTotalKg: 1200,
      capacidadePesoUtilKg: 1000,
      ocupacaoPesoPct: 120,
      volumeTotalM3: 6.5,
      capacidadeVolumeM3: 8,
      ocupacaoVolumePct: 81.25,
      volumesTotais: 12,
      capacidadeVolumesMax: 20,
      sobrecargaDetectada: true,
      sobrecargaAutorizada: true,
      sobrecargaJustificativa: 'Aprovado pelo despachante'
    },
    reimpressoesCount: 2,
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
        enderecoResumo: 'Rua A, 10',
        prioridade: 1,
        statusParada: 'PENDENTE',
        carregada: false,
        pesoTotalKg: 500,
        volumeTotalM3: 3,
        quantidadeVolumes: 5,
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
        enderecoResumo: 'Rua B, 20',
        prioridade: 2,
        statusParada: 'PENDENTE',
        carregada: false,
        pesoTotalKg: 700,
        volumeTotalM3: 3.5,
        quantidadeVolumes: 7,
        vendaIds: [11]
      }
    ],
    registrosCarregamento: []
  };

  const sampleEligibleOrder: OrdemEntregaResponse = {
    id: 503,
    numeroOrdem: 'OE-503',
    qrToken: 'QR-503',
    vendaIds: [12],
    clienteNome: 'Cliente C',
    enderecoEntregaResumo: 'Rua C, 30',
    status: 'AGUARDANDO_CARREGAMENTO',
    pesoTotalKg: 1200,
    volumeTotalM3: 5,
    quantidadeVolumes: 10,
    reimpressoesCount: 0,
    itens: [],
    volumes: [],
    documentos: []
  };

  const sampleConsolidado: RomaneioConsolidadoClientesResponse = {
    cargaId: 701,
    numeroRomaneio: 'ROM-000701',
    codigoManifesto: 'MAN-701',
    dataProgramada: '2026-12-18',
    totalClientes: 2,
    totalOrdens: 2,
    totalPedidos: 2,
    pesoTotalKg: 1200,
    volumeTotalM3: 6.5,
    volumesTotais: 12,
    clientes: [
      {
        clienteId: 1,
        clienteNome: 'Cliente A',
        enderecoResumo: 'Rua A, 10',
        primeiraSequenciaFifo: 1,
        ordemEntregaIds: [501],
        numerosOrdem: ['OE-501'],
        vendaIds: [10],
        numerosVenda: ['V-10'],
        documentosFiscais: ['NF-100'],
        pesoTotalKg: 500,
        volumeTotalM3: 3,
        volumesTotais: 5,
        itensConsolidados: [
          {
            produtoId: 9,
            descricaoProduto: 'Cimento',
            unidadeMedida: 'SC',
            quantidadeTotal: 10,
            vendaIds: [10],
            numerosVenda: ['V-10'],
            fragil: false
          }
        ]
      }
    ]
  };

  beforeEach(() => {
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarCargas',
      'obterCarga',
      'criarCarga',
      'atualizarCarga',
      'adicionarOrdensCarga',
      'removerOrdemCarga',
      'reordenarParadasCarga',
      'cancelarCarga',
      'obterRomaneioPorCliente',
      'baixarPdfRomaneio',
      'baixarPdfCarregamentoLifo',
      'listarOrdensEntrega',
      'listVeiculos',
      'listMotoristas',
      'listAjudantes',
      'listRotas',
      'listRegioes'
    ]);

    apiSpy.listarCargas.and.returnValue(
      of({ content: [sampleCarga], totalElements: 1, totalPages: 2, number: 0, size: 20 })
    );
    apiSpy.obterCarga.and.returnValue(of(sampleCarga));
    apiSpy.criarCarga.and.returnValue(of(sampleCarga));
    apiSpy.atualizarCarga.and.returnValue(of(sampleCarga));
    apiSpy.adicionarOrdensCarga.and.returnValue(of(sampleCarga));
    apiSpy.removerOrdemCarga.and.returnValue(of({ ...sampleCarga, paradas: [sampleCarga.paradas[0]] }));
    apiSpy.reordenarParadasCarga.and.returnValue(of(sampleCarga));
    apiSpy.cancelarCarga.and.returnValue(of({ ...sampleCarga, status: 'CANCELADA' }));
    apiSpy.obterRomaneioPorCliente.and.returnValue(of(sampleConsolidado));
    apiSpy.baixarPdfRomaneio.and.returnValue(of(new Blob(['%PDF-1.4'], { type: 'application/pdf' })));
    apiSpy.baixarPdfCarregamentoLifo.and.returnValue(of(new Blob(['%PDF-1.4'], { type: 'application/pdf' })));
    apiSpy.listarOrdensEntrega.and.returnValue(
      of({ content: [sampleEligibleOrder], totalElements: 1, totalPages: 1, number: 0, size: 100 })
    );
    apiSpy.listVeiculos.and.returnValue(
      of([
        {
          id: 1,
          placa: 'ABC1D23',
          modelo: 'HR',
          tipoVeiculo: 'UTILITARIO',
          taraKg: 1500,
          capacidadePesoKg: 1000,
          capacidadeVolumeM3: 8,
          capacidadePaletes: 2,
          status: 'DISPONIVEL',
          ativo: true
        }
      ])
    );
    apiSpy.listMotoristas.and.returnValue(of([]));
    apiSpy.listAjudantes.and.returnValue(of([{ id: 5, nome: 'Pedro', status: 'ATIVO', ativo: true }]));
    apiSpy.listRotas.and.returnValue(of([]));
    apiSpy.listRegioes.and.returnValue(of([]));

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    printSpy = jasmine.createSpyObj<CommercialDocumentPrintService>('CommercialDocumentPrintService', [
      'fromRomaneio',
      'fromRelatorioCarregamento',
      'openPreview'
    ]);
    Object.assign(printSpy, {
      effectiveDocument: signal(null),
      selectedFormat: signal('A4'),
      secondCopy: signal(false),
      downloadingPdf: signal(false),
      pdfError: signal('')
    });
    printSpy.fromRomaneio.and.returnValue({ kind: 'ROMANEIO', hideFinancialValues: true } as never);
    printSpy.fromRelatorioCarregamento.and.returnValue({ kind: 'RELATORIO_CARREGAMENTO', hideFinancialValues: true } as never);

    TestBed.configureTestingModule({
      imports: [LogisticsLoadsPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: CommercialDocumentPrintService, useValue: printSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_DESPACHANTE']);
  });

  it('monta carga com previa de capacidade/sobrecarga, override autorizado e edita carga planejada', () => {
    const fixture = TestBed.createComponent(LogisticsLoadsPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.openCreateForm();
    cmp.formVeiculoId = 1;
    cmp.onFormVehicleChange(1);
    cmp.toggleAjudante(5);
    cmp.toggleFormOrder(503);
    expect(cmp.draftCapacityPreview().sobrecarga).toBeTrue();
    expect(cmp.draftCapacityPreview().pesoPct).toBe(120);

    cmp.formAutorizarSobrecarga = true;
    cmp.formSobrecargaJustificativa = 'Viagem curta autorizada';
    cmp.saveCarga();
    expect(apiSpy.criarCarga).toHaveBeenCalledWith(
      jasmine.objectContaining({
        veiculoId: 1,
        ajudanteIds: [5],
        ordemEntregaIds: [503],
        autorizarSobrecarga: true,
        sobrecargaJustificativa: 'Viagem curta autorizada'
      })
    );

    // Edicao
    cmp.openEditForm(sampleCarga);
    cmp.formObservacoes = 'Atualizado';
    cmp.saveCarga();
    expect(apiSpy.atualizarCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({ observacoes: 'Atualizado' })
    );
  });

  it('reordena paradas FIFO/LIFO, adiciona/remove ordens, exibe consolidado por cliente e imprime PDFs', () => {
    const fixture = TestBed.createComponent(LogisticsLoadsPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    cmp.selectCarga(sampleCarga);
    fixture.detectChanges();
    expect(cmp.volumesPct(sampleCarga)).toBe(60);
    expect(cmp.editableParadas().map((p) => p.ordemEntregaId)).toEqual([501, 502]);

    // Move 502 para cima -> inverte FIFO/LIFO
    cmp.moveParada(1, -1);
    expect(cmp.editableParadas().map((p) => p.ordemEntregaId)).toEqual([502, 501]);
    expect(cmp.paradasDirty()).toBeTrue();

    cmp.salvarOrdemParadas(sampleCarga);
    expect(apiSpy.reordenarParadasCarga).toHaveBeenCalledWith(
      701,
      jasmine.objectContaining({
        paradas: [
          jasmine.objectContaining({ ordemEntregaId: 502 }),
          jasmine.objectContaining({ ordemEntregaId: 501 })
        ]
      })
    );

    // Adicionar / remover ordem
    cmp.toggleAddOrder(503);
    cmp.addAutorizarSobrecarga = true;
    cmp.addSobrecargaJustificativa = 'Override manual';
    cmp.adicionarOrdensNaCarga(sampleCarga);
    expect(apiSpy.adicionarOrdensCarga).toHaveBeenCalledWith(701, {
      ordemEntregaIds: [503],
      autorizarSobrecarga: true,
      sobrecargaJustificativa: 'Override manual'
    });

    cmp.removerOrdemDaCarga(sampleCarga, 502);
    expect(apiSpy.removerOrdemCarga).toHaveBeenCalledWith(701, 502);

    // Romaneio consolidado por cliente
    cmp.setDetailTab('CONSOLIDADO_CLIENTES');
    expect(apiSpy.obterRomaneioPorCliente).toHaveBeenCalledWith(701);
    expect(cmp.romaneioConsolidado()?.clientes.length).toBe(1);

    // Previews e PDFs
    cmp.openRomaneioPreview(sampleCarga, false);
    cmp.openRomaneioPreview(sampleCarga, true);
    cmp.openLifoPreview(sampleCarga);
    expect(printSpy.fromRomaneio).toHaveBeenCalledTimes(2);
    expect(printSpy.fromRelatorioCarregamento).toHaveBeenCalledTimes(1);

    cmp.downloadRomaneioPdf(sampleCarga, false);
    cmp.downloadRomaneioPdf(sampleCarga, true);
    cmp.downloadLifoPdf(sampleCarga);
    expect(apiSpy.baixarPdfRomaneio).toHaveBeenCalledWith(701, false);
    expect(apiSpy.baixarPdfRomaneio).toHaveBeenCalledWith(701, true);
    expect(apiSpy.baixarPdfCarregamentoLifo).toHaveBeenCalledWith(701);

    // Cancelar e navegar para expedicao
    cmp.toggleCancelCargaPanel();
    cmp.cancelMotivo = 'Mudanca de frota';
    cmp.confirmarCancelamentoCarga(sampleCarga);
    expect(apiSpy.cancelarCarga).toHaveBeenCalledWith(701, { motivo: 'Mudanca de frota' });

    cmp.goToDispatch(701);
    expect(navSpy).toHaveBeenCalledWith(['/logistics/dispatch'], { queryParams: { cargaId: 701 } });

    // Filtros e erro
    cmp.filterStatus = 'PLANEJADA';
    cmp.applyFilters();
    cmp.goPage(1);
    cmp.clearFilters();
    apiSpy.reordenarParadasCarga.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Ordem invalida' } })));
    cmp.salvarOrdemParadas(sampleCarga);
    expect(cmp.errorMessages()).toContain('Ordem invalida');
  });
});
