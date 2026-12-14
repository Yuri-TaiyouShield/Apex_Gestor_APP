import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  ComprovanteEntregaResponse,
  MotoristaCargaResponse
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsDriverPage } from './logistics-driver.page';

describe('LogisticsDriverPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleCarga: MotoristaCargaResponse = {
    cargaId: 900,
    numeroRomaneio: 'ROM-000900',
    codigoManifesto: 'MAN-900',
    status: 'EM_TRANSITO',
    dataProgramada: '2026-12-14',
    veiculoId: 1,
    veiculoPlaca: 'BRA2E19',
    veiculoModelo: 'Iveco Daily',
    motoristaId: 7,
    motoristaNome: 'Carlos Motorista',
    totalParadas: 2,
    paradasConcluidas: 0,
    paradasPendentes: 2,
    requerConferenciaRetorno: false,
    paradas: [
      {
        paradaId: 2,
        ordemEntregaId: 602,
        numeroOrdem: 'OE-602',
        sequenciaEntregaFifo: 2,
        ordemCarregamentoLifo: 1,
        statusParada: 'EM_TRANSITO',
        statusOrdem: 'EM_TRANSPORTE',
        clienteNome: 'Cliente Segundo',
        destinatarioNome: 'Pedro',
        destinatarioTelefone: '(61) 98888-0002',
        enderecoResumo: 'Rua B, 200',
        quantidadeVolumes: 2,
        pesoTotalKg: 80,
        possuiPod: false,
        itens: [
          {
            ordemEntregaItemId: 21,
            produtoId: 102,
            descricaoProduto: 'Tinta Acrílica 18L',
            unidadeMedida: 'LT',
            quantidadeProgramada: 4,
            quantidadeCarregada: 4,
            quantidadeEntregue: 0,
            quantidadeRetornada: 0,
            saldoPendente: 4,
            fragil: true
          }
        ]
      },
      {
        paradaId: 1,
        ordemEntregaId: 601,
        numeroOrdem: 'OE-601',
        sequenciaEntregaFifo: 1,
        ordemCarregamentoLifo: 2,
        statusParada: 'EM_TRANSITO',
        statusOrdem: 'EM_TRANSPORTE',
        clienteNome: 'Cliente Primeiro',
        destinatarioNome: 'Maria',
        destinatarioTelefone: '(61) 98888-0001',
        enderecoResumo: 'Rua A, 100',
        enderecoReferencia: 'Ao lado da padaria',
        instrucoesAcesso: 'Portão lateral',
        observacaoMotorista: 'Ligar antes de chegar',
        horarioPrevisto: '09:30',
        quantidadeVolumes: 3,
        pesoTotalKg: 150,
        possuiPod: false,
        itens: [
          {
            ordemEntregaItemId: 11,
            produtoId: 101,
            descricaoProduto: 'Cimento CP-II 50kg',
            unidadeMedida: 'SC',
            quantidadeProgramada: 10,
            quantidadeCarregada: 10,
            quantidadeEntregue: 0,
            quantidadeRetornada: 0,
            saldoPendente: 10,
            fragil: false
          }
        ]
      }
    ]
  };

  const integralPodResponse: ComprovanteEntregaResponse = {
    id: 1001,
    ordemEntregaId: 601,
    cargaId: 900,
    tipoEntrega: 'INTEGRAL',
    recebedorNome: 'Maria',
    entregueEm: '2026-12-14T10:00:00',
    statusOrdemAtual: 'ENTREGUE',
    statusCargaAtual: 'EM_TRANSITO',
    requerConferenciaRetorno: false,
    itens: []
  };

  beforeEach(() => {
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarMinhasCargasMotorista',
      'registrarChegadaOrdem',
      'uploadEvidenciaMultipart',
      'registrarPodOrdem',
      'registrarQualidadeOrdem',
      'encerrarCargaTransporte'
    ]);

    apiSpy.listarMinhasCargasMotorista.and.returnValue(of([sampleCarga]));
    apiSpy.registrarChegadaOrdem.and.returnValue(
      of({
        ordemEntregaId: 601,
        numeroOrdem: 'OE-601',
        cargaId: 900,
        statusOrdem: 'CHEGADA_DESTINO',
        statusParada: 'CHEGADA',
        chegadaEm: '2026-12-14T09:45:00',
        eventoId: 10,
        replayIdempotente: false
      })
    );
    apiSpy.uploadEvidenciaMultipart.and.callFake((_blob, params) =>
      of({
        id: params.tipoEvidencia === 'ASSINATURA_POD' ? 501 : 502,
        tipoEvidencia: params.tipoEvidencia,
        nomeOriginal: 'evidencia.png',
        mimeType: 'image/png',
        tamanhoBytes: 120,
        sha256: 'abc',
        criadoEm: '2026-12-14T09:50:00',
        conteudoUrl: '/api/logistica/transporte/evidencias/501/conteudo'
      })
    );
    apiSpy.registrarPodOrdem.and.returnValue(of(integralPodResponse));
    apiSpy.registrarQualidadeOrdem.and.returnValue(
      of({
        id: 77,
        ordemEntregaId: 601,
        notaGeral: 5,
        pontualidadeOk: true,
        integridadeOk: true,
        atendimentoOk: true,
        respondidoEm: '2026-12-14T10:05:00'
      })
    );
    apiSpy.encerrarCargaTransporte.and.returnValue(
      of({
        cargaId: 900,
        numeroRomaneio: 'ROM-000900',
        status: 'ENCERRADA',
        encerradaEm: '2026-12-14T12:00:00',
        totalParadas: 2,
        paradasEntregues: 2
      })
    );

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);

    TestBed.configureTestingModule({
      imports: [LogisticsDriverPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_MOTORISTA']);
  });

  it('ordena paradas em FIFO, registra chegada com degradacao graciosa de GPS e envia POD integral com assinatura, foto e qualidade inline', async () => {
    const fixture = TestBed.createComponent(LogisticsDriverPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    spyOn(cmp, 'captureGeoSafe').and.resolveTo({ latitude: -15.79, longitude: -47.88, precisaoM: 15 });

    // Paradas em ordem FIFO (601 antes de 602)
    expect(cmp.sortedParadas().map((p) => p.ordemEntregaId)).toEqual([601, 602]);
    expect(cmp.canRegisterPod()).toBeTrue();
    expect(cmp.canCloseLoad()).toBeFalse();

    const firstStop = cmp.sortedParadas()[0];
    await cmp.registerArrival(firstStop);
    expect(apiSpy.registrarChegadaOrdem).toHaveBeenCalledWith(
      601,
      jasmine.objectContaining({
        origem: 'MOBILE_MOTORISTA',
        latitude: -15.79,
        longitude: -47.88,
        precisaoM: 15
      }),
      jasmine.any(String)
    );
    expect(toastSpy.success).toHaveBeenCalled();

    // Abrir POD integral e anexar assinatura + foto + questionario inline
    cmp.togglePodForm(firstStop);
    const draft = cmp.activePodDraft()!;
    expect(draft.ordemEntregaId).toBe(601);
    expect(draft.mode).toBe('INTEGRAL');

    cmp.onSignatureConfirmed({
      blob: new Blob(['sig'], { type: 'image/png' }),
      dataUrl: 'data:image/png;base64,AA==',
      fileName: 'assinatura.png',
      mimeType: 'image/png',
      sizeBytes: 3
    });
    cmp.onPhotoCaptured({
      file: new File([new Blob(['jpg'], { type: 'image/jpeg' })], 'foto.jpg', { type: 'image/jpeg' }),
      blob: new Blob(['jpg'], { type: 'image/jpeg' }),
      previewUrl: 'blob:photo',
      width: 800,
      height: 600,
      sizeBytes: 3,
      mimeType: 'image/jpeg'
    });

    const updatedDraft = cmp.activePodDraft()!;
    updatedDraft.recebedorNome = 'Maria Souza';
    updatedDraft.recebedorDocumento = '123456';
    updatedDraft.includeQuality = true;
    updatedDraft.notaGeral = 5;
    updatedDraft.comentarioQualidade = 'Ótima entrega';

    await cmp.submitPod(firstStop, updatedDraft);

    expect(apiSpy.uploadEvidenciaMultipart).toHaveBeenCalledTimes(2);
    expect(apiSpy.registrarPodOrdem).toHaveBeenCalledWith(
      601,
      jasmine.objectContaining({
        recebedorNome: 'Maria Souza',
        assinaturaEvidenciaId: 501,
        fotoEvidenciaId: 502,
        origem: 'MOBILE_MOTORISTA',
        questionario: jasmine.objectContaining({ notaGeral: 5, comentario: 'Ótima entrega' })
      }),
      updatedDraft.idempotencyKey
    );
    expect(cmp.activePodDraft()).toBeNull();
  });

  it('registra POD parcial item a item, questionario rapido, encerramento de carga por gestor e trata conflito 409', async () => {
    const fixture = TestBed.createComponent(LogisticsDriverPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);
    spyOn(cmp, 'captureGeoSafe').and.resolveTo(null);

    const secondStop = cmp.sortedParadas()[1];
    cmp.togglePodForm(secondStop);
    cmp.setPodMode('PARCIAL');

    const draft = cmp.activePodDraft()!;
    draft.recebedorNome = 'Pedro Lima';
    draft.itens[0].quantidadeEntregue = 2;
    draft.itens[0].motivoNaoEntrega = '2 latas amassadas';
    expect(cmp.nonDeliveredQty(draft.itens[0])).toBe(2);

    apiSpy.registrarPodOrdem.and.returnValue(
      of({
        ...integralPodResponse,
        ordemEntregaId: 602,
        tipoEntrega: 'PARCIAL',
        statusOrdemAtual: 'PARCIALMENTE_ENTREGUE',
        statusCargaAtual: 'EM_CONFERENCIA_RETORNO',
        requerConferenciaRetorno: true
      })
    );

    await cmp.submitPod(secondStop, draft);
    expect(apiSpy.registrarPodOrdem).toHaveBeenCalledWith(
      602,
      jasmine.objectContaining({
        itens: [
          jasmine.objectContaining({
            ordemEntregaItemId: 21,
            quantidadeEntregue: 2,
            quantidadeNaoEntregue: 2,
            motivoNaoEntrega: '2 latas amassadas'
          })
        ]
      }),
      draft.idempotencyKey
    );
    expect(toastSpy.warning).toHaveBeenCalled();

    // Questionario rapido standalone
    cmp.toggleQuickQuality(601);
    cmp.quickQualityNota = 4;
    cmp.quickQualityComentario = 'Pontual';
    cmp.submitQuickQuality(cmp.sortedParadas()[0]);
    expect(apiSpy.registrarQualidadeOrdem).toHaveBeenCalledWith(
      601,
      jasmine.objectContaining({ notaGeral: 4, comentario: 'Pontual' })
    );

    // Gestor (MANIFEST_MANAGE) encerra carga
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
    expect(cmp.canCloseLoad()).toBeTrue();
    cmp.closeLoadObservacao = 'Tudo entregue';
    cmp.encerrarCarga({ ...sampleCarga, paradasPendentes: 0, paradasConcluidas: 2 });
    expect(apiSpy.encerrarCargaTransporte).toHaveBeenCalledWith(900, { observacao: 'Tudo entregue' });

    // Conflito 409 ao encerrar carga com retorno pendente
    apiSpy.encerrarCargaTransporte.and.returnValue(
      throwError(() => ({ status: 409, error: { detail: 'Carga possui retorno pendente' } }))
    );
    cmp.encerrarCarga(sampleCarga);
    expect(cmp.errorMessages()).toContain('Carga possui retorno pendente');

    // Navegacao
    cmp.goToTracking();
    cmp.goToOrderTimeline(601);
    expect(navSpy).toHaveBeenCalledWith(['/logistics/tracking']);
    expect(navSpy).toHaveBeenCalledWith(['/logistics/tracking'], { queryParams: { ordemId: 601 } });
  });
});
