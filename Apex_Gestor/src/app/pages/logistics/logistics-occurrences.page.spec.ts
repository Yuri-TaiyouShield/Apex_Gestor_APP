import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  CargaResponse,
  OcorrenciaResponse,
  OrdemEntregaResponse,
  RetornoMercadoriaResponse
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsOccurrencesPage } from './logistics-occurrences.page';

describe('LogisticsOccurrencesPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleOrdem: OrdemEntregaResponse = {
    id: 401,
    numeroOrdem: 'OE-000401',
    qrToken: 'QR-401',
    vendaId: 90,
    vendaIds: [90],
    clienteNome: 'Construtora Beta',
    status: 'EM_TRANSPORTE',
    pesoTotalKg: 100,
    volumeTotalM3: 0.5,
    quantidadeVolumes: 2,
    reimpressoesCount: 0,
    itens: [
      {
        id: 11,
        produtoId: 5,
        descricaoProduto: 'Cimento CP-II 50kg',
        quantidadeProgramada: 10,
        quantidadeCarregada: 10,
        quantidadeEntregue: 0,
        quantidadeRetornada: 0,
        fragil: false
      }
    ],
    volumes: [],
    documentos: []
  };

  const sampleCarga: CargaResponse = {
    id: 88,
    numeroRomaneio: 'ROM-00088',
    codigoManifesto: 'MAN-00088',
    status: 'EM_CONFERENCIA_RETORNO',
    dataProgramada: '2026-12-14',
    capacidade: {
      pesoTotalKg: 100,
      volumeTotalM3: 0.5,
      volumesTotais: 2,
      sobrecargaDetectada: false,
      sobrecargaAutorizada: false
    },
    reimpressoesCount: 0,
    ajudantes: [],
    paradas: [],
    registrosCarregamento: []
  };

  const sampleOccurrence: OcorrenciaResponse = {
    id: 501,
    ordemEntregaId: 401,
    numeroOrdem: 'OE-000401',
    cargaId: 88,
    numeroRomaneio: 'ROM-00088',
    vendaId: 90,
    tipoCodigo: 'CLIENTE_AUSENTE',
    descricao: 'Cliente ausente na entrega',
    encaminhamento: 'RETORNAR_FILIAL',
    status: 'ABERTA',
    evidenciaId: 7001,
    ocorridoEm: '2026-12-14T10:00:00',
    itens: [{ ordemEntregaItemId: 11, produtoId: 5, quantidade: 2 }],
    retornoGeradoId: 601,
    criadoEm: '2026-12-14T10:00:00'
  };

  const sampleReturn: RetornoMercadoriaResponse = {
    id: 601,
    cargaId: 88,
    numeroRomaneio: 'ROM-00088',
    statusCarga: 'EM_CONFERENCIA_RETORNO',
    ordemEntregaId: 401,
    numeroOrdem: 'OE-000401',
    ocorrenciaId: 501,
    status: 'AGUARDANDO_CONFERENCIA',
    cargaEncerrada: false,
    pendenciaFinanceiraIndicada: false,
    itens: [
      {
        id: 1,
        ordemEntregaItemId: 11,
        produtoId: 5,
        descricaoProduto: 'Cimento CP-II 50kg',
        quantidadeRetornada: 10,
        condicaoFisica: 'AGUARDANDO_AVALIACAO',
        acaoDestino: 'AGUARDANDO_AVALIACAO',
        pendenciaFinanceiraIndicada: false
      }
    ],
    criadoEm: '2026-12-14T10:05:00'
  };

  beforeEach(async () => {
    localStorage.clear();
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarOcorrencias',
      'obterOcorrencia',
      'criarOcorrencia',
      'tratarOcorrencia',
      'listarRetornos',
      'obterRetorno',
      'abrirRetorno',
      'conferirRetorno',
      'encerrarCargaRetorno',
      'listarOrdensEntrega',
      'listarCargas',
      'listMotivosOcorrencia',
      'listJanelas',
      'uploadEvidenciaMultipart',
      'baixarEvidenciaConteudo'
    ]);
    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);

    apiSpy.listarOcorrencias.and.returnValue(
      of({ content: [sampleOccurrence], totalElements: 1, totalPages: 1, number: 0, size: 20 })
    );
    apiSpy.listarRetornos.and.returnValue(
      of({ content: [sampleReturn], totalElements: 1, totalPages: 1, number: 0, size: 20 })
    );
    apiSpy.obterRetorno.and.returnValue(of(sampleReturn));
    apiSpy.listarOrdensEntrega.and.returnValue(
      of({ content: [sampleOrdem], totalElements: 1, totalPages: 1, number: 0, size: 100 })
    );
    apiSpy.listarCargas.and.returnValue(
      of({ content: [sampleCarga], totalElements: 1, totalPages: 1, number: 0, size: 100 })
    );
    apiSpy.listMotivosOcorrencia.and.returnValue(
      of([
        {
          id: 1,
          codigo: 'AVARIA_TRANSPORTE',
          descricao: 'Avaria',
          categoria: 'AVARIA',
          exigeFoto: true,
          permiteReagendamento: true,
          geraEstornoEstoque: false,
          ativo: true
        },
        {
          id: 2,
          codigo: 'CLIENTE_AUSENTE',
          descricao: 'Ausente',
          categoria: 'ENTREGA',
          exigeFoto: false,
          permiteReagendamento: true,
          geraEstornoEstoque: false,
          ativo: true
        }
      ])
    );
    apiSpy.listJanelas.and.returnValue(
      of([
        {
          id: 3,
          codigo: 'MANHA',
          nome: 'Manhã',
          horaInicio: '08:00',
          horaFim: '12:00',
          capacidadePedidos: 10,
          capacidadePesoKg: 1000,
          capacidadeVolumeM3: 10,
          ativo: true
        }
      ])
    );
    apiSpy.uploadEvidenciaMultipart.and.returnValue(
      of({
        id: 7009,
        tipoEvidencia: 'FOTO_OCORRENCIA',
        nomeOriginal: 'avaria.jpg',
        mimeType: 'image/jpeg',
        tamanhoBytes: 120,
        sha256: 'abc',
        criadoEm: '2026-12-14T10:00:00',
        conteudoUrl: '/api/logistica/transporte/evidencias/7009/conteudo'
      })
    );
    apiSpy.baixarEvidenciaConteudo.and.returnValue(of(new Blob(['img'], { type: 'image/jpeg' })));

    await TestBed.configureTestingModule({
      imports: [LogisticsOccurrencesPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({}) } }
        }
      ]
    }).compileComponents();

    const session = TestBed.inject(SessionService);
    session.setRoles(['ROLE_SUPERVISOR']);
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('lista, cria ocorrencia com validacao de foto/ordem, trata ocorrencia e navega para retorno', () => {
    apiSpy.criarOcorrencia.and.returnValue(of(sampleOccurrence));
    apiSpy.tratarOcorrencia.and.returnValue(
      of({ ...sampleOccurrence, status: 'RESOLVIDA', resolucaoObservacao: 'Reagendado' })
    );

    const fixture = TestBed.createComponent(LogisticsOccurrencesPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.occurrencesPage().content.length).toBe(1);
    cmp.toggleCreateOccurrence();

    // Sem ordem/carga/venda e sem descricao deve bloquear
    cmp.submitCreateOccurrence();
    expect(cmp.errorMessages().length).toBe(2);

    // Motivo que exige foto bloqueia sem evidencia
    cmp.onSelectOrdemForOccurrence(401);
    cmp.onSelectMotivo(1);
    cmp.newOccDescricao = 'Caixa avariada';
    cmp.submitCreateOccurrence();
    expect(cmp.errorMessages()[0]).toContain('evidência fotográfica');

    // Upload da foto e selecao de item
    const fotoBlob = new Blob(['jpg'], { type: 'image/jpeg' });
    cmp.uploadOccurrenceEvidence({
      file: new File([fotoBlob], 'avaria.jpg', { type: 'image/jpeg' }),
      blob: fotoBlob,
      mimeType: 'image/jpeg',
      previewUrl: 'blob:1',
      width: 640,
      height: 480,
      sizeBytes: fotoBlob.size
    });
    expect(cmp.newOccEvidenciaId()).toBe(7009);
    cmp.newOccOrdemItens()[0].selected = true;
    cmp.newOccOrdemItens()[0].quantidade = 2;
    cmp.newOccEncaminhamento = 'REAGENDAR';
    cmp.newOccNovaData = '2026-12-20';
    cmp.newOccNovaJanelaId = 3;
    cmp.submitCreateOccurrence();

    expect(apiSpy.criarOcorrencia).toHaveBeenCalled();
    expect(toastSpy.success).toHaveBeenCalled();

    // Selecionar e tratar ocorrencia
    cmp.selectOccurrence(sampleOccurrence);
    fixture.detectChanges();
    cmp.loadEvidencePreview(7001);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.l5-evidence-card .l5-evidence-img')).toBeTruthy();
    cmp.clearEvidencePreview();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.l5-evidence-card')).toBeNull();

    cmp.treatStatus = 'RESOLVIDA';
    cmp.treatObservacao = 'Tratativa concluida';
    cmp.submitTreatOccurrence(sampleOccurrence);
    expect(apiSpy.tratarOcorrencia).toHaveBeenCalledWith(501, jasmine.objectContaining({ novoStatus: 'RESOLVIDA' }));

    // Saltar para retorno gerado
    cmp.jumpToReturn(601);
    expect(cmp.activeTab()).toBe('RETURNS');
    expect(apiSpy.obterRetorno).toHaveBeenCalledWith(601);
  });

  it('executa triagem fisica de retorno, exibe aviso financeiro em DEVOLVER_ESTOQUE e encerra carga', () => {
    apiSpy.abrirRetorno.and.returnValue(of(sampleReturn));
    apiSpy.conferirRetorno.and.returnValue(
      of({
        ...sampleReturn,
        status: 'CONCLUIDO',
        pendenciaFinanceiraIndicada: true,
        cargaEncerrada: false,
        itens: [
          {
            ...sampleReturn.itens[0],
            condicaoFisica: 'INTEGRO_COMERCIALIZAVEL',
            acaoDestino: 'DEVOLVER_ESTOQUE',
            pendenciaFinanceiraIndicada: true
          }
        ]
      })
    );
    apiSpy.encerrarCargaRetorno.and.returnValue(
      of({ ...sampleReturn, status: 'CONCLUIDO', statusCarga: 'ENCERRADA', cargaEncerrada: true })
    );

    const fixture = TestBed.createComponent(LogisticsOccurrencesPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.selectTab('RETURNS');
    fixture.detectChanges();

    // Abrir novo retorno
    cmp.toggleOpenReturn();
    cmp.openRetCargaId = 88;
    cmp.openRetOrdemId = 401;
    cmp.submitOpenReturn();
    expect(apiSpy.abrirRetorno).toHaveBeenCalled();

    // Triagem item a item
    const draft = cmp.triageDrafts()[0];
    cmp.onDraftCondicaoChange(draft, 'INTEGRO_COMERCIALIZAVEL');
    cmp.onDraftAcaoChange(draft, 'DEVOLVER_ESTOQUE');
    fixture.detectChanges();

    // Deve exibir banner de pendencia financeira sem estorno automatico
    expect(cmp.hasFinancialPendingWarning()).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('sem estorno automático');

    // Se mudar condicao fisica para AVARIADO, reseta DEVOLVER_ESTOQUE
    cmp.onDraftCondicaoChange(draft, 'AVARIADO');
    expect(cmp.triageDrafts()[0].acaoDestino).toBe('AGUARDANDO_AVALIACAO');

    // Volta para INTEGRO_COMERCIALIZAVEL + DEVOLVER_ESTOQUE e conclui conferencia
    cmp.onDraftCondicaoChange(cmp.triageDrafts()[0], 'INTEGRO_COMERCIALIZAVEL');
    cmp.onDraftAcaoChange(cmp.triageDrafts()[0], 'DEVOLVER_ESTOQUE');
    cmp.triageEncerrarCargaAuto = false;
    cmp.submitConferirRetorno(sampleReturn);
    expect(apiSpy.conferirRetorno).toHaveBeenCalled();

    // Botao Encerrar Carga explicito
    cmp.submitEncerrarCargaRetorno(88);
    expect(apiSpy.encerrarCargaRetorno).toHaveBeenCalledWith(88);
    expect(toastSpy.success).toHaveBeenCalled();
  });

  it('navega para timeline e dashboard e trata erros de API', () => {
    apiSpy.listarOcorrencias.and.returnValue(
      throwError(() => ({ status: 500, error: { message: 'Erro ocorrências' } }))
    );
    const fixture = TestBed.createComponent(LogisticsOccurrencesPage);
    fixture.detectChanges();

    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(fixture.componentInstance.errorMessages()).toEqual(['Erro ocorrências']);
    fixture.componentInstance.openTracking(401);
    expect(navSpy).toHaveBeenCalledWith(['/logistics/tracking'], { queryParams: { ordemId: 401 } });
  });
});
