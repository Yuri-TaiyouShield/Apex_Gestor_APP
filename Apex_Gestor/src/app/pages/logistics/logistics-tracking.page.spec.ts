import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  NotificacaoOutboxResponse,
  OrdemEntregaResponse,
  TimelineOrdemResponse
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsTrackingPage } from './logistics-tracking.page';

describe('LogisticsTrackingPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleOrdem: OrdemEntregaResponse = {
    id: 401,
    numeroOrdem: 'OE-000401',
    qrToken: 'QR-401',
    vendaIds: [10],
    clienteNome: 'Construtora Beta',
    status: 'ENTREGUE',
    destinatarioNome: 'João Recebedor',
    destinatarioTelefone: '(61) 99999-1234',
    enderecoEntregaResumo: 'QNA 12 Lote 4, Taguatinga',
    pesoTotalKg: 120,
    volumeTotalM3: 0.8,
    quantidadeVolumes: 3,
    dataProgramada: '2026-12-14',
    reimpressoesCount: 0,
    itens: [],
    volumes: [],
    documentos: []
  };

  const sampleTimeline: TimelineOrdemResponse = {
    ordemEntregaId: 401,
    numeroOrdem: 'OE-000401',
    statusAtual: 'ENTREGUE',
    clienteNome: 'Construtora Beta',
    destinatarioNome: 'João Recebedor',
    destinatarioTelefone: '(61) 99999-1234',
    enderecoEntregaResumo: 'QNA 12 Lote 4, Taguatinga',
    dataProgramada: '2026-12-14',
    cargaId: 88,
    numeroRomaneio: 'ROM-00088',
    eventos: [
      {
        id: 1,
        ordemEntregaId: 401,
        etapa: 'EM_TRANSPORTE',
        statusAnterior: 'CARREGADA',
        statusNovo: 'EM_TRANSPORTE',
        descricao: 'Carga saiu da expedição',
        atorNome: 'Ana Despachante',
        origem: 'WEB',
        ocorridoEm: '2026-12-14T08:00:00'
      },
      {
        id: 2,
        ordemEntregaId: 401,
        etapa: 'ENTREGA_CONCLUIDA',
        statusAnterior: 'CHEGADA_DESTINO',
        statusNovo: 'ENTREGUE',
        descricao: 'Entregue integralmente',
        atorNome: 'Carlos Motorista',
        origem: 'MOBILE_MOTORISTA',
        latitude: -15.83,
        longitude: -48.05,
        precisaoM: 10,
        ocorridoEm: '2026-12-14T10:15:00'
      }
    ],
    comprovantes: [
      {
        id: 901,
        ordemEntregaId: 401,
        cargaId: 88,
        tipoEntrega: 'INTEGRAL',
        recebedorNome: 'João Recebedor',
        recebedorDocumento: '***.456.789-**',
        entregueEm: '2026-12-14T10:15:00',
        observacoes: 'Recebido na obra',
        assinaturaEvidenciaId: 7001,
        fotoEvidenciaId: 7002,
        latitude: -15.83,
        longitude: -48.05,
        statusOrdemAtual: 'ENTREGUE',
        statusCargaAtual: 'EM_TRANSITO',
        requerConferenciaRetorno: false,
        itens: [
          {
            id: 1,
            ordemEntregaItemId: 11,
            produtoId: 5,
            descricaoProduto: 'Cimento CP-II 50kg',
            quantidadeProgramada: 10,
            quantidadeEntregue: 10,
            quantidadeNaoEntregue: 0
          }
        ]
      }
    ],
    questionarios: [
      {
        id: 301,
        ordemEntregaId: 401,
        comprovanteId: 901,
        notaGeral: 5,
        pontualidadeOk: true,
        integridadeOk: true,
        atendimentoOk: true,
        comentario: 'Rápido e sem avarias',
        respondidoPor: 'João Recebedor',
        respondidoEm: '2026-12-14T10:16:00'
      }
    ]
  };

  const sampleNotification: NotificacaoOutboxResponse = {
    id: 55,
    eventoTipo: 'ENTREGA_CONCLUIDA',
    canal: 'IN_APP',
    referenciaTipo: 'ORDEM_ENTREGA',
    referenciaId: 401,
    destinatario: 'cliente@beta.com',
    assunto: 'Entrega OE-000401 concluída',
    status: 'ENVIADA',
    tentativas: 1,
    enviadaEm: '2026-12-14T10:15:02',
    criadoEm: '2026-12-14T10:15:00'
  };

  beforeEach(() => {
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarOrdensEntrega',
      'obterTimelineOrdem',
      'baixarEvidenciaConteudo',
      'registrarQualidadeOrdem',
      'listarNotificacoesLogistica'
    ]);

    apiSpy.listarOrdensEntrega.and.returnValue(
      of({ content: [sampleOrdem], totalElements: 1, totalPages: 1, number: 0, size: 30 })
    );
    apiSpy.obterTimelineOrdem.and.returnValue(of(sampleTimeline));
    apiSpy.baixarEvidenciaConteudo.and.returnValue(of(new Blob(['png'], { type: 'image/png' })));
    apiSpy.registrarQualidadeOrdem.and.returnValue(of(sampleTimeline.questionarios[0]));
    apiSpy.listarNotificacoesLogistica.and.returnValue(
      of({ content: [sampleNotification], totalElements: 1, totalPages: 2, number: 0, size: 20 })
    );

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);

    TestBed.configureTestingModule({
      imports: [LogisticsTrackingPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({ ordemId: '401' }) } }
        },
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
  });

  it('auto-seleciona ordem da rota, carrega timeline, baixa evidencias seguras com revokeObjectURL e trata 410 LGPD', () => {
    const createUrlSpy = spyOn(URL, 'createObjectURL').and.returnValue('blob:mock-evidence');
    const revokeUrlSpy = spyOn(URL, 'revokeObjectURL').and.callThrough();

    const fixture = TestBed.createComponent(LogisticsTrackingPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.selectedOrdemId()).toBe(401);
    expect(apiSpy.obterTimelineOrdem).toHaveBeenCalledWith(401);
    expect(fixture.nativeElement.textContent).toContain('OE-000401');
    expect(fixture.nativeElement.textContent).toContain('João Recebedor');

    // Carregar assinatura via HttpClient autenticado
    cmp.loadEvidence(7001);
    fixture.detectChanges();
    expect(apiSpy.baixarEvidenciaConteudo).toHaveBeenCalledWith(7001);
    expect(createUrlSpy).toHaveBeenCalled();
    expect(cmp.evidenceState(7001)?.url).toBe('blob:mock-evidence');

    // Fechar evidencia revoga ObjectURL
    cmp.closeEvidence(7001);
    expect(revokeUrlSpy).toHaveBeenCalledWith('blob:mock-evidence');
    expect(cmp.evidenceState(7001)).toBeUndefined();

    // Erro 410 Gone (expurgado LGPD)
    apiSpy.baixarEvidenciaConteudo.and.returnValue(throwError(() => ({ status: 410 })));
    cmp.loadEvidence(7002);
    fixture.detectChanges();
    expect(cmp.evidenceState(7002)?.error).toContain('LGPD');

    // Carregar novamente para verificar revoke automatico no destroy
    apiSpy.baixarEvidenciaConteudo.and.returnValue(of(new Blob(['img'], { type: 'image/png' })));
    cmp.loadEvidence(7001);
    const revokesBefore = revokeUrlSpy.calls.count();
    fixture.destroy();
    expect(revokeUrlSpy.calls.count()).toBeGreaterThan(revokesBefore);
  });

  it('envia questionario de qualidade, alterna ordem da timeline, filtra aba Notificacoes Outbox e navega para painel do motorista', () => {
    const fixture = TestBed.createComponent(LogisticsTrackingPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    cmp.toggleReverseTimeline();
    expect(cmp.reverseTimeline()).toBeTrue();

    cmp.qualityNota = 4;
    cmp.qualityRespondidoPor = 'João';
    cmp.qualityComentario = 'Muito bom';
    cmp.submitQuality(sampleTimeline);
    expect(apiSpy.registrarQualidadeOrdem).toHaveBeenCalledWith(
      401,
      jasmine.objectContaining({ comprovanteId: 901, notaGeral: 4, respondidoPor: 'João', comentario: 'Muito bom' })
    );
    expect(toastSpy.success).toHaveBeenCalled();

    cmp.selectStatusFilter('ENTREGUE');
    expect(apiSpy.listarOrdensEntrega).toHaveBeenCalledWith(jasmine.objectContaining({ status: 'ENTREGUE' }));

    // Aba Notificacoes Outbox
    cmp.selectTab('NOTIFICATIONS');
    fixture.detectChanges();
    expect(apiSpy.listarNotificacoesLogistica).toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Entrega OE-000401 concluída');

    cmp.notifCanal = 'IN_APP';
    cmp.notifStatus = 'ENVIADA';
    cmp.loadNotifications(1);
    expect(apiSpy.listarNotificacoesLogistica).toHaveBeenCalledWith(
      jasmine.objectContaining({ canal: 'IN_APP', status: 'ENVIADA', page: 1 })
    );

    cmp.refreshActiveTab();
    cmp.goToDriverPanel();
    expect(navSpy).toHaveBeenCalledWith(['/logistics/driver']);

    // Erro ao carregar notificacoes
    apiSpy.listarNotificacoesLogistica.and.returnValue(
      throwError(() => ({ status: 500, error: { detail: 'Falha outbox' } }))
    );
    cmp.loadNotifications(0);
    expect(cmp.errorMessages()).toContain('Falha outbox');
  });
});
