import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { groupDisponibilidadeByDay, toLocalDateTimeIso } from '../models/logistics.models';
import { LogisticsApiService } from './logistics-api.service';

describe('LogisticsApiService', () => {
  let service: LogisticsApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://127.0.0.1:8080${p}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(undefined) } },
        LogisticsApiService
      ]
    });
    service = TestBed.inject(LogisticsApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('consulta e salva parametros da filial e classifica modalidades', () => {
    service.getParametros().subscribe((res) => {
      expect(res.pesoLimiteRetiradaImediataKg).toBe(30);
    });
    const getReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/parametros');
    expect(getReq.request.method).toBe('GET');
    getReq.flush({ pesoLimiteRetiradaImediataKg: 30 });

    service
      .saveParametros({
        politicaEstoque: 'BAIXA_CAIXA_COM_CUSTODIA',
        reservarPreCaixa: true,
        exigirConferenciaCega: false,
        bloquearSobrecargaVeiculo: true,
        toleranciaSobrecargaPct: 5,
        permitirAgendamentoParcial: true,
        prazoMinimoHorasAgendamento: 2,
        prazoValidadeRetiradaDias: 7,
        slaSeparacaoMinutos: 120,
        slaExpedicaoMinutos: 60,
        pesoLimiteRetiradaImediataKg: 40,
        volumeLimiteRetiradaImediataM3: 0.3
      })
      .subscribe((res) => expect(res.pesoLimiteRetiradaImediataKg).toBe(40));
    const putReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/parametros');
    expect(putReq.request.method).toBe('PUT');
    putReq.flush({ pesoLimiteRetiradaImediataKg: 40 });

    service
      .classificarModalidade({
        clienteSolicitaEntrega: true,
        itens: [{ produtoId: 1, quantidade: 5 }]
      })
      .subscribe((res) => {
        expect(res.modalidadeDominante).toBe('ENTREGA_DOMICILIO');
        expect(res.pedidoHibrido).toBeFalse();
      });
    const clsReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/classificar-modalidade');
    expect(clsReq.request.method).toBe('POST');
    expect(clsReq.request.body).toEqual({
      clienteSolicitaEntrega: true,
      itens: [{ produtoId: 1, quantidade: 5 }]
    });
    clsReq.flush({
      modalidadeDominante: 'ENTREGA_DOMICILIO',
      pedidoHibrido: false,
      pesoTotalKg: 120,
      volumeTotalM3: 0.9,
      itens: []
    });
  });

  it('executa CRUD de frota, rotas, enderecos, janelas, bloqueios e motivos com PATCH desativar e DELETE bloqueios', () => {
    service.listVeiculos().subscribe((r) => expect(r.length).toBe(1));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/veiculos').flush([{ id: 1, placa: 'ABC1234', modelo: 'Fiorino' }]);

    service.createVeiculo({ placa: 'XYZ9999', modelo: 'Van' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/veiculos').request.method).toBe('POST');

    service.updateVeiculo(1, { placa: 'XYZ9999', modelo: 'Van' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/veiculos/1').request.method).toBe('PUT');

    service.deleteVeiculo(1).subscribe();
    const deactVeh = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/veiculos/1/desativar');
    expect(deactVeh.request.method).toBe('PATCH');
    deactVeh.flush({ id: 1, ativo: false });

    service.listMotoristas().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motoristas').flush([]);
    service.createMotorista({ nome: 'Carlos', cpf: '12345678901', cnh: '111', categoriaCnh: 'C', validadeCnh: '2028-01-01' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motoristas').flush({});
    service.updateMotorista(2, { nome: 'Carlos' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motoristas/2').flush({});
    service.deleteMotorista(2).subscribe();
    const deactMot = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motoristas/2/desativar');
    expect(deactMot.request.method).toBe('PATCH');
    deactMot.flush({});

    service.listAjudantes().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ajudantes').flush([]);
    service.createAjudante({ nome: 'Joao' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ajudantes').flush({});
    service.updateAjudante(3, { nome: 'Joao' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ajudantes/3').flush({});
    service.deleteAjudante(3).subscribe();
    const deactAju = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ajudantes/3/desativar');
    expect(deactAju.request.method).toBe('PATCH');
    deactAju.flush({});

    service.listRegioes().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/regioes').flush([]);
    service.createRegiao({ codigo: 'SUL', nome: 'Sul' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/regioes').flush({});
    service.updateRegiao(4, { codigo: 'SUL', nome: 'Sul' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/regioes/4').flush({});
    service.deleteRegiao(4).subscribe();
    const deactReg = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/regioes/4/desativar');
    expect(deactReg.request.method).toBe('PATCH');
    deactReg.flush({});

    service.listRotas().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/rotas').flush([]);
    service.createRota({ codigo: 'RT1', nome: 'Rota 1', bairros: [] }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/rotas').flush({});
    service.updateRota(5, { codigo: 'RT1', nome: 'Rota 1', bairros: [] }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/rotas/5').flush({});
    service.deleteRota(5).subscribe();
    const deactRota = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/rotas/5/desativar');
    expect(deactRota.request.method).toBe('PATCH');
    deactRota.flush({});

    service.listEnderecosEstoque().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/enderecos-estoque').flush([]);
    service.createEnderecoEstoque({ codigo: 'A1', rua: 'R01' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/enderecos-estoque').flush({});
    service.updateEnderecoEstoque(6, { codigo: 'A1', rua: 'R01' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/enderecos-estoque/6').flush({});
    service.deleteEnderecoEstoque(6).subscribe();
    const deactEnd = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/enderecos-estoque/6/desativar');
    expect(deactEnd.request.method).toBe('PATCH');
    deactEnd.flush({});

    service.listJanelas().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/janelas').flush([]);
    service.createJanela({ codigo: 'M1', nome: 'Manha' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/janelas').flush({});
    service.updateJanela(7, { codigo: 'M1', nome: 'Manha' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/janelas/7').flush({});
    service.deleteJanela(7).subscribe();
    const deactJan = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/janelas/7/desativar');
    expect(deactJan.request.method).toBe('PATCH');
    deactJan.flush({});

    service.listBloqueios().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/bloqueios').flush([]);
    service.createBloqueio({ dataBloqueio: '2026-12-25', motivo: 'Feriado', tipoBloqueio: 'FERIADO' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/bloqueios').flush({});
    service.updateBloqueio(8, { dataBloqueio: '2026-12-25', motivo: 'Feriado', tipoBloqueio: 'FERIADO' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/bloqueios/8').request.method).toBe('PUT');
    service.deleteBloqueio(8).subscribe();
    const delBlq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/bloqueios/8');
    expect(delBlq.request.method).toBe('DELETE');
    delBlq.flush(null);

    service.listMotivosOcorrencia().subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motivos-ocorrencia').flush([]);
    service.createMotivoOcorrencia({ codigo: 'AUS', descricao: 'Ausente' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motivos-ocorrencia').flush({});
    service.updateMotivoOcorrencia(9, { codigo: 'AUS', descricao: 'Ausente' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motivos-ocorrencia/9').flush({});
    service.deleteMotivoOcorrencia(9).subscribe();
    const deactMotv = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/motivos-ocorrencia/9/desativar');
    expect(deactMotv.request.method).toBe('PATCH');
    deactMotv.flush({});
  });

  it('consulta disponibilidade plana, pedidos pendentes, calendario e executa agendamentos com POST reagendar', () => {
    service
      .consultarDisponibilidade({
        dataInicio: '2026-12-10',
        dataFim: '2026-12-10',
        regiaoId: 1,
        modalidade: 'ENTREGA_DOMICILIO'
      })
      .subscribe((slots) => {
        expect(slots.length).toBe(1);
        const grouped = groupDisponibilidadeByDay(slots);
        expect(grouped.length).toBe(1);
        expect(grouped[0].disponivel).toBeTrue();
        expect(grouped[0].slots[0].vagasRestantes).toBe(8);
      });
    const dispReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/disponibilidade');
    expect(dispReq.request.params.get('dataInicio')).toBe('2026-12-10');
    expect(dispReq.request.params.get('dataFim')).toBe('2026-12-10');
    expect(dispReq.request.params.get('regiaoId')).toBe('1');
    expect(dispReq.request.params.get('modalidade')).toBe('ENTREGA_DOMICILIO');
    dispReq.flush([
      {
        dataEntrega: '2026-12-10',
        janelaId: 1,
        janelaCodigo: 'MANHA',
        janelaNome: 'Manha',
        horaInicio: '08:00',
        horaFim: '12:00',
        modalidade: 'ENTREGA_DOMICILIO',
        regiaoId: 1,
        capacidadePedidos: 10,
        pedidosAlocados: 2,
        vagasRestantes: 8,
        capacidadePesoKg: 2000,
        pesoAlocadoKg: 300,
        capacidadeVolumeM3: 10,
        volumeAlocadoM3: 1.5,
        bloqueado: false,
        motivoBloqueio: null
      }
    ]);

    service.listarPedidosPendentes({ q: 'Maria' }).subscribe((rows) => expect(rows.length).toBe(1));
    httpMock
      .expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/pedidos-pendentes')
      .flush({
        content: [{ vendaId: 50, clienteNome: 'Maria', saldoPendenteTotal: 5, itens: [] }],
        totalElements: 1,
        totalPages: 1,
        page: 0,
        size: 20
      });

    service
      .criarAgendamento(
        {
          vendaId: 50,
          modalidade: 'ENTREGA_DOMICILIO',
          dataAgendada: '2026-12-10',
          itens: [{ produtoId: 10, quantidade: 4 }]
        },
        'idem-log-1'
      )
      .subscribe((ag) => expect(ag.id).toBe(100));
    const postAg = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/agendamentos');
    expect(postAg.request.headers.get('Idempotency-Key')).toBe('idem-log-1');
    expect(postAg.request.body.dataAgendada).toBe('2026-12-10');
    postAg.flush({ id: 100, vendaId: 50, itens: [] });

    service.listarAgendamentos({ status: 'PRONTO_RETIRADA', q: 'AG-100' }).subscribe();
    const listReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/agendamentos');
    expect(listReq.request.params.get('status')).toBe('PRONTO_RETIRADA');
    expect(listReq.request.params.get('q')).toBe('AG-100');
    listReq.flush([]);

    service.listarAgendamentosPorVenda(50).subscribe();
    httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/agendamentos').flush([]);

    service.listarAgendamentosPorCliente(7).subscribe();
    httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/agendamentos').flush([]);

    service.obterAgendamento(100).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/agendamentos/100').flush({ id: 100 });

    service.calendarioAgendamentos({ dataInicio: '2026-12-01', dataFim: '2026-12-31' }).subscribe((days) => {
      expect(days.length).toBe(1);
      expect(days[0].totalAgendamentos).toBe(0);
    });
    httpMock
      .expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/agendamentos/calendario')
      .flush([{ data: '2026-12-10', bloqueado: false, motivoBloqueio: null, totalAgendamentos: 0, agendamentos: [] }]);

    service
      .reagendarAgendamento(100, { novaDataAgendada: '2026-12-12', motivo: 'Solicitado' })
      .subscribe();
    const reagReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/agendamentos/100/reagendar');
    expect(reagReq.request.method).toBe('POST');
    expect(reagReq.request.body.novaDataAgendada).toBe('2026-12-12');
    reagReq.flush({ id: 100, status: 'REAGENDADO' });

    service.cancelarAgendamento(100, { motivo: 'Cliente desistiu' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/agendamentos/100/cancelar').request.method).toBe('POST');
  });

  it('executa operacoes do Lote 2: filas, separacao, bipagem, PDF+QR, retirada balcao, conferencia e divergencias', () => {
    service.listarFilasSeparacao().subscribe((filas) => {
      expect(filas.length).toBe(1);
      expect(filas[0].expressasRetirada).toBe(2);
    });
    httpMock
      .expectOne('http://127.0.0.1:8080/api/logistica/separacoes/filas')
      .flush([{ status: 'AGUARDANDO_SEPARACAO', total: 5, expressasRetirada: 2, entregasDomicilio: 3 }]);

    service
      .listarSeparacoes({
        status: 'AGUARDANDO_SEPARACAO',
        modalidadeCanal: 'RETIRADA_EXPEDICAO',
        tipoLote: 'AGRUPADA',
        prioridade: 1,
        numeroPedido: 'V-10',
        clienteNome: 'Obra',
        codigoBarras: '789',
        localizacao: 'RUA-A',
        page: 0,
        size: 10
      })
      .subscribe((pageRes) => expect(pageRes.content.length).toBe(1));
    const listSep = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/separacoes');
    expect(listSep.request.params.get('status')).toBe('AGUARDANDO_SEPARACAO');
    expect(listSep.request.params.get('modalidadeCanal')).toBe('RETIRADA_EXPEDICAO');
    expect(listSep.request.params.get('tipoLote')).toBe('AGRUPADA');
    expect(listSep.request.params.get('localizacao')).toBe('RUA-A');
    listSep.flush({ content: [{ id: 10, codigoLote: 'SEP-0010', itens: [], divergencias: [] }], totalElements: 1, totalPages: 1, page: 0, size: 10 });

    service.obterSeparacao(10).subscribe((l) => expect(l.codigoLote).toBe('SEP-0010'));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/10').flush({ id: 10, codigoLote: 'SEP-0010' });

    service
      .criarSeparacao({ agendamentoIds: [1, 2], tipoLote: 'AGRUPADA', prioridade: 2 }, 'idem-sep-1')
      .subscribe((l) => expect(l.id).toBe(11));
    const createSep = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes');
    expect(createSep.request.method).toBe('POST');
    expect(createSep.request.headers.get('Idempotency-Key')).toBe('idem-sep-1');
    createSep.flush({ id: 11, codigoLote: 'SEP-0011' });

    service.liberarSeparacao(11).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/liberar').request.method).toBe('POST');

    service.iniciarSeparacao(11, 42).subscribe();
    const initSep = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/separacoes/11/iniciar');
    expect(initSep.request.params.get('separadorUsuarioId')).toBe('42');
    initSep.flush({ id: 11, status: 'EM_SEPARACAO' });

    service.separarItem(11, 99, { quantidadeSeparada: 5, motivoDivergencia: 'Parcial' }).subscribe();
    const sepItem = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/itens/99/separar');
    expect(sepItem.request.body.quantidadeSeparada).toBe(5);
    sepItem.flush({ id: 11 });

    service.biparSeparacao(11, { codigoBarras: '7890001112223', quantidadeLida: 1 }).subscribe();
    const bipReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/bipar');
    expect(bipReq.request.body.codigoBarras).toBe('7890001112223');
    bipReq.flush({ id: 11 });

    service.finalizarSeparacao(11, { observacoes: 'Pronto' }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/finalizar').flush({ id: 11 });

    service.cancelarSeparacao(11, { motivo: 'Desistencia', cancelarAgendamento: false }).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/cancelar').flush({ id: 11, status: 'CANCELADA' });

    service
      .entregarBalcaoSeparacao(
        11,
        { codigoRetirada: 'RET-1234', recebedorNome: 'Joao Silva', recebedorDocumento: '123456' },
        'idem-balcao-1'
      )
      .subscribe();
    const balcaoReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/entregar-balcao');
    expect(balcaoReq.request.headers.get('Idempotency-Key')).toBe('idem-balcao-1');
    expect(balcaoReq.request.body.codigoRetirada).toBe('RET-1234');
    balcaoReq.flush({ id: 11 });

    service.baixarPdfSeparacao(11).subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const pdfReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/pdf');
    expect(pdfReq.request.responseType).toBe('blob');
    pdfReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    service.iniciarConferencia(11, { volumesEsperados: 3 }, 'idem-conf-1').subscribe((c) => expect(c.id).toBe(55));
    const initConf = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/conferencia/iniciar');
    expect(initConf.request.headers.get('Idempotency-Key')).toBe('idem-conf-1');
    initConf.flush({ id: 55, loteId: 11, conferenciaCega: true, status: 'EM_CONFERENCIA', itens: [], divergencias: [] });

    service.obterConferenciaDoLote(11).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/separacoes/11/conferencia').flush({ id: 55 });

    service.obterConferencia(55).subscribe();
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/conferencias/55').flush({ id: 55 });

    service
      .registrarConferencia(55, {
        volumesConferidos: 3,
        itens: [{ separacaoItemId: 99, quantidadeConferida: 5, danificado: false }]
      })
      .subscribe();
    const regConf = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/conferencias/55/registrar');
    expect(regConf.request.body.volumesConferidos).toBe(3);
    regConf.flush({ id: 55, status: 'CONCLUIDA' });

    service
      .aprovarDivergenciaSeparacao(77, { encaminhamento: 'ENTREGA_PARCIAL', justificativa: 'Aprovado pelo gestor' })
      .subscribe((d) => expect(d.statusResolucao).toBe('APROVADA'));
    const divReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/divergencias/77/aprovar');
    expect(divReq.request.body.justificativa).toBe('Aprovado pelo gestor');
    divReq.flush({ id: 77, statusResolucao: 'APROVADA' });
  });

  it('executa operacoes do Lote 3: ordens de entrega, volumes, documentos, reagendamento, cargas, FIFO/LIFO, checklist, carregamento, saida e 3 PDFs', () => {
    service
      .listarOrdensEntrega({ status: 'AGUARDANDO_CARREGAMENTO', q: 'OE-1', page: 0, size: 10 })
      .subscribe((res) => expect(res.content.length).toBe(1));
    const listOrd = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/ordens-entrega');
    expect(listOrd.request.params.get('status')).toBe('AGUARDANDO_CARREGAMENTO');
    expect(listOrd.request.params.get('q')).toBe('OE-1');
    listOrd.flush({ content: [{ id: 101, numeroOrdem: 'OE-001' }], totalElements: 1, totalPages: 1, page: 0, size: 10 });

    service.obterOrdemEntrega(101).subscribe((o) => expect(o.numeroOrdem).toBe('OE-001'));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101').flush({ id: 101, numeroOrdem: 'OE-001' });

    service.obterOrdemEntregaPorQr('QR-TOK-1').subscribe((o) => expect(o.id).toBe(101));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/qr/QR-TOK-1').flush({ id: 101 });

    service.gerarOrdemEntrega({ agendamentoIds: [1, 2], quantidadeVolumes: 3 }, 'idem-oe-1').subscribe((o) => expect(o.id).toBe(101));
    const genOrd = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega');
    expect(genOrd.request.method).toBe('POST');
    expect(genOrd.request.headers.get('Idempotency-Key')).toBe('idem-oe-1');
    genOrd.flush({ id: 101 });

    service.gerarVolumesOrdem(101, { quantidadeVolumes: 4, descricaoPadrao: 'Caixa' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/volumes/gerar').request.method).toBe('POST');

    service.adicionarVolumeOrdem(101, { pesoKg: 12.5, volumeM3: 0.2, descricao: 'Palete' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/volumes').request.method).toBe('POST');

    service.removerVolumeOrdem(101, 55).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/volumes/55').request.method).toBe('DELETE');

    service.vincularDocumentoOrdem(101, { tipoDocumento: 'NFE', numeroDocumento: '12345' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/documentos').request.method).toBe('POST');

    service.removerDocumentoOrdem(101, 66).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/documentos/66').request.method).toBe('DELETE');

    service.reagendarDestinoOrdem(101, { novaDataProgramada: '2026-12-20', motivo: 'Cliente pediu alteracao' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/reagendar-destino').request.method).toBe('PUT');

    service.cancelarOrdemEntrega(101, { motivo: 'Desistencia cliente' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/cancelar').request.method).toBe('POST');

    service.baixarPdfOrdemEntrega(101).subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const ordPdf = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ordens-entrega/101/pdf');
    expect(ordPdf.request.responseType).toBe('blob');
    ordPdf.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    service.listarCargas({ status: 'PLANEJADA', veiculoId: 3, motoristaId: 4, rotaId: 5, page: 0, size: 15 }).subscribe((res) => {
      expect(res.content.length).toBe(1);
    });
    const listCargas = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/cargas');
    expect(listCargas.request.params.get('status')).toBe('PLANEJADA');
    expect(listCargas.request.params.get('veiculoId')).toBe('3');
    listCargas.flush({ content: [{ id: 201, numeroRomaneio: 'ROM-001' }], totalElements: 1, totalPages: 1, page: 0, size: 15 });

    service.obterCarga(201).subscribe((c) => expect(c.numeroRomaneio).toBe('ROM-001'));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201').flush({ id: 201, numeroRomaneio: 'ROM-001' });

    service.criarCarga({ dataProgramada: '2026-12-15', veiculoId: 3, ordemEntregaIds: [101] }, 'idem-carga-1').subscribe();
    const createCarga = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas');
    expect(createCarga.request.headers.get('Idempotency-Key')).toBe('idem-carga-1');
    createCarga.flush({ id: 201 });

    service.atualizarCarga(201, { motoristaId: 8, autorizarSobrecarga: true, sobrecargaJustificativa: 'Aprovado' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201').request.method).toBe('PUT');

    service.adicionarOrdensCarga(201, { ordemEntregaIds: [102] }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/ordens').request.method).toBe('POST');

    service.removerOrdemCarga(201, 102).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/ordens/102').request.method).toBe('DELETE');

    service.reordenarParadasCarga(201, { paradas: [{ ordemEntregaId: 101, prioridade: 1 }] }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/paradas/reordenar').request.method).toBe('PUT');

    service.cancelarCarga(201, { motivo: 'Troca de veiculo' }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/cancelar').request.method).toBe('POST');

    service.obterRomaneioPorCliente(201).subscribe((r) => expect(r.totalClientes).toBe(1));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/romaneio-clientes').flush({ cargaId: 201, totalClientes: 1, clientes: [] });

    service.baixarPdfRomaneio(201, true).subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const romPdf = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/cargas/201/romaneio/pdf');
    expect(romPdf.request.params.get('agruparPorCliente')).toBe('true');
    expect(romPdf.request.responseType).toBe('blob');
    romPdf.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    service.baixarPdfCarregamentoLifo(201).subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const lifoPdf = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/carregamento/pdf');
    expect(lifoPdf.request.responseType).toBe('blob');
    lifoPdf.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    service.avaliarChecklistSaida(201).subscribe((chk) => expect(chk.aptoParaSaida).toBeTrue());
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/checklist-saida').flush({ cargaId: 201, aptoParaSaida: true, itens: [] });

    service.iniciarCarregamentoCarga(201).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/carregamento/iniciar').request.method).toBe('POST');

    service.registrarCarregamentoCarga(201, { codigoBarrasLido: 'VOL-001' }, 'idem-load-1').subscribe();
    const regLoad = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/carregamento/registrar');
    expect(regLoad.request.headers.get('Idempotency-Key')).toBe('idem-load-1');
    regLoad.flush({ id: 201 });

    service.finalizarCarregamentoCarga(201, { confirmarPendentes: true }).subscribe();
    expect(httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/carregamento/finalizar').request.method).toBe('POST');

    service.autorizarSaidaCarga(201, { observacao: 'Liberado' }, 'idem-disp-1').subscribe();
    const authDisp = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/cargas/201/autorizar-saida');
    expect(authDisp.request.headers.get('Idempotency-Key')).toBe('idem-disp-1');
    authDisp.flush({ id: 201, status: 'EM_TRANSITO' });
  });

  it('executa operacoes do Lote 4: timeline, minhas-cargas, chegada, evidencias multipart/base64/blob, POD, qualidade, encerrar carga e outbox notificacoes', () => {
    const iso = toLocalDateTimeIso(new Date(2026, 11, 14, 9, 5, 3));
    expect(iso).toBe('2026-12-14T09:05:03');

    service.obterTimelineOrdem(301).subscribe((tl) => {
      expect(tl.numeroOrdem).toBe('OE-301');
      expect(tl.eventos.length).toBe(1);
    });
    httpMock
      .expectOne('http://127.0.0.1:8080/api/logistica/transporte/ordens/301/timeline')
      .flush({
        ordemEntregaId: 301,
        numeroOrdem: 'OE-301',
        statusAtual: 'EM_TRANSPORTE',
        eventos: [{ id: 1, etapa: 'EM_TRANSPORTE', origem: 'WEB', ocorridoEm: '2026-12-14T09:00:00' }],
        comprovantes: [],
        questionarios: []
      });

    service.listarMinhasCargasMotorista().subscribe((cargas) => {
      expect(cargas.length).toBe(1);
      expect(cargas[0].numeroRomaneio).toBe('ROM-301');
    });
    httpMock
      .expectOne('http://127.0.0.1:8080/api/logistica/transporte/motorista/minhas-cargas')
      .flush([{ cargaId: 501, numeroRomaneio: 'ROM-301', status: 'EM_TRANSITO', paradas: [] }]);

    service
      .registrarChegadaOrdem(
        301,
        {
          origem: 'MOBILE_MOTORISTA',
          latitude: -15.79,
          longitude: -47.88,
          capturedAtClient: '2026-12-14T09:30:00',
          clientEventId: 'evt-arr-1'
        },
        'idem-arr-1'
      )
      .subscribe((res) => expect(res.statusParada).toBe('CHEGADA'));
    const arrReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/ordens/301/chegada');
    expect(arrReq.request.method).toBe('POST');
    expect(arrReq.request.headers.get('Idempotency-Key')).toBe('idem-arr-1');
    expect(arrReq.request.body.clientEventId).toBe('evt-arr-1');
    arrReq.flush({
      ordemEntregaId: 301,
      numeroOrdem: 'OE-301',
      statusOrdem: 'CHEGADA_DESTINO',
      statusParada: 'CHEGADA',
      chegadaEm: '2026-12-14T09:30:01',
      eventoId: 10,
      replayIdempotente: false
    });

    const sigBlob = new Blob(['png-bytes'], { type: 'image/png' });
    service
      .uploadEvidenciaMultipart(
        sigBlob,
        { tipoEvidencia: 'ASSINATURA_POD', referenciaTipo: 'ORDEM_ENTREGA', referenciaId: 301, retencaoDias: 90 },
        'assinatura.png'
      )
      .subscribe((ev) => expect(ev.id).toBe(801));
    const upMulti = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/evidencias');
    expect(upMulti.request.method).toBe('POST');
    expect(upMulti.request.body instanceof FormData).toBeTrue();
    const formData = upMulti.request.body as FormData;
    expect(formData.get('tipoEvidencia')).toBe('ASSINATURA_POD');
    expect(formData.get('referenciaTipo')).toBe('ORDEM_ENTREGA');
    expect(formData.get('referenciaId')).toBe('301');
    expect(formData.get('retencaoDias')).toBe('90');
    upMulti.flush({ id: 801, tipoEvidencia: 'ASSINATURA_POD', mimeType: 'image/png' });

    service
      .uploadEvidenciaBase64({
        tipoEvidencia: 'FOTO_POD',
        referenciaTipo: 'ORDEM_ENTREGA',
        referenciaId: 301,
        nomeOriginal: 'foto.jpg',
        mimeType: 'image/jpeg',
        conteudoBase64: 'AAAA'
      })
      .subscribe((ev) => expect(ev.id).toBe(802));
    const upB64 = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/evidencias');
    expect(upB64.request.body.tipoEvidencia).toBe('FOTO_POD');
    upB64.flush({ id: 802, tipoEvidencia: 'FOTO_POD', mimeType: 'image/jpeg' });

    service.baixarEvidenciaConteudo(801).subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const dlReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/evidencias/801/conteudo');
    expect(dlReq.request.responseType).toBe('blob');
    dlReq.flush(new Blob(['png'], { type: 'image/png' }));

    service
      .registrarPodOrdem(
        301,
        {
          recebedorNome: 'Maria Silva',
          assinaturaEvidenciaId: 801,
          fotoEvidenciaId: 802,
          origem: 'MOBILE_MOTORISTA',
          clientEventId: 'evt-pod-1',
          capturedAtClient: '2026-12-14T10:00:00',
          itens: [{ ordemEntregaItemId: 1, quantidadeEntregue: 5, quantidadeNaoEntregue: 0 }]
        },
        'idem-pod-1'
      )
      .subscribe((pod) => expect(pod.tipoEntrega).toBe('INTEGRAL'));
    const podReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/ordens/301/pod');
    expect(podReq.request.method).toBe('POST');
    expect(podReq.request.headers.get('Idempotency-Key')).toBe('idem-pod-1');
    expect(podReq.request.body.recebedorNome).toBe('Maria Silva');
    podReq.flush({ id: 901, ordemEntregaId: 301, tipoEntrega: 'INTEGRAL', statusOrdemAtual: 'ENTREGUE', itens: [] });

    service
      .registrarQualidadeOrdem(301, {
        comprovanteId: 901,
        notaGeral: 5,
        pontualidadeOk: true,
        integridadeOk: true,
        atendimentoOk: true,
        comentario: 'Excelente'
      })
      .subscribe((q) => expect(q.notaGeral).toBe(5));
    const qualReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/ordens/301/qualidade');
    expect(qualReq.request.method).toBe('POST');
    qualReq.flush({ id: 701, ordemEntregaId: 301, notaGeral: 5, pontualidadeOk: true, integridadeOk: true, atendimentoOk: true });

    service.encerrarCargaTransporte(501, { observacao: 'Rota concluida' }).subscribe((res) => {
      expect(res.status).toBe('ENCERRADA');
    });
    const closeReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/transporte/cargas/501/encerrar');
    expect(closeReq.request.method).toBe('POST');
    closeReq.flush({ cargaId: 501, numeroRomaneio: 'ROM-301', status: 'ENCERRADA', totalParadas: 1, paradasEntregues: 1 });

    service
      .listarNotificacoesLogistica({
        eventoTipo: 'ENTREGA_CONCLUIDA',
        canal: 'IN_APP',
        status: 'ENVIADA',
        referenciaId: 301,
        page: 0,
        size: 10
      })
      .subscribe((pageRes) => expect(pageRes.content.length).toBe(1));
    const notifReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/notificacoes');
    expect(notifReq.request.params.get('eventoTipo')).toBe('ENTREGA_CONCLUIDA');
    expect(notifReq.request.params.get('canal')).toBe('IN_APP');
    expect(notifReq.request.params.get('status')).toBe('ENVIADA');
    expect(notifReq.request.params.get('referenciaId')).toBe('301');
    notifReq.flush({
      content: [{ id: 1, eventoTipo: 'ENTREGA_CONCLUIDA', canal: 'IN_APP', status: 'ENVIADA', tentativas: 1 }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 10
    });
  });

  it('cobre endpoints do Lote 5 (ocorrencias, retornos, dashboard, indicadores e 20 relatorios CSV/PDF)', () => {
    service
      .listarOcorrencias({
        status: 'ABERTA',
        encaminhamento: 'REAGENDAR',
        tipoCodigo: 'CLIENTE_AUSENTE',
        q: 'portao',
        page: 0,
        size: 10
      })
      .subscribe((res) => expect(res.content.length).toBe(1));
    const occListReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/ocorrencias');
    expect(occListReq.request.params.get('status')).toBe('ABERTA');
    expect(occListReq.request.params.get('encaminhamento')).toBe('REAGENDAR');
    expect(occListReq.request.params.get('tipoCodigo')).toBe('CLIENTE_AUSENTE');
    expect(occListReq.request.params.get('q')).toBe('portao');
    occListReq.flush({
      content: [{ id: 51, tipoCodigo: 'CLIENTE_AUSENTE', encaminhamento: 'REAGENDAR', status: 'ABERTA', itens: [] }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 10
    });

    service.obterOcorrencia(51).subscribe((oc) => expect(oc.id).toBe(51));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ocorrencias/51').flush({
      id: 51,
      tipoCodigo: 'CLIENTE_AUSENTE',
      encaminhamento: 'REAGENDAR',
      status: 'ABERTA',
      itens: []
    });

    service
      .criarOcorrencia(
        {
          ordemEntregaId: 301,
          tipoCodigo: 'CLIENTE_AUSENTE',
          descricao: 'Cliente ausente na entrega',
          encaminhamento: 'REAGENDAR',
          novaDataReagendamento: '2026-12-20'
        },
        'idem-occ-1'
      )
      .subscribe((oc) => expect(oc.id).toBe(52));
    const occCreateReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ocorrencias');
    expect(occCreateReq.request.method).toBe('POST');
    expect(occCreateReq.request.headers.get('Idempotency-Key')).toBe('idem-occ-1');
    occCreateReq.flush({ id: 52, status: 'ABERTA', encaminhamento: 'REAGENDAR', itens: [] });

    service
      .tratarOcorrencia(52, {
        novoStatus: 'RESOLVIDA',
        encaminhamento: 'RETORNAR_FILIAL',
        resolucaoObservacao: 'Retorno aberto',
        abrirRetornoAutomatico: true
      })
      .subscribe((oc) => expect(oc.retornoGeradoId).toBe(71));
    const occTreatReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/ocorrencias/52/tratar');
    expect(occTreatReq.request.method).toBe('POST');
    occTreatReq.flush({ id: 52, status: 'RESOLVIDA', retornoGeradoId: 71, itens: [] });

    service
      .listarRetornos({ status: 'AGUARDANDO_CONFERENCIA', cargaId: 501, page: 0, size: 10 })
      .subscribe((res) => expect(res.content[0].id).toBe(71));
    const retListReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/retornos');
    expect(retListReq.request.params.get('status')).toBe('AGUARDANDO_CONFERENCIA');
    expect(retListReq.request.params.get('cargaId')).toBe('501');
    retListReq.flush({
      content: [{ id: 71, cargaId: 501, status: 'AGUARDANDO_CONFERENCIA', itens: [] }],
      totalElements: 1,
      totalPages: 1,
      number: 0,
      size: 10
    });

    service.obterRetorno(71).subscribe((r) => expect(r.cargaId).toBe(501));
    httpMock.expectOne('http://127.0.0.1:8080/api/logistica/retornos/71').flush({
      id: 71,
      cargaId: 501,
      status: 'AGUARDANDO_CONFERENCIA',
      itens: []
    });

    service
      .abrirRetorno({ cargaId: 501, ordemEntregaId: 301, observacoes: 'Recusa' }, 'idem-ret-open')
      .subscribe((r) => expect(r.id).toBe(72));
    const retOpenReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/retornos');
    expect(retOpenReq.request.method).toBe('POST');
    expect(retOpenReq.request.headers.get('Idempotency-Key')).toBe('idem-ret-open');
    retOpenReq.flush({ id: 72, cargaId: 501, status: 'AGUARDANDO_CONFERENCIA', itens: [] });

    service
      .conferirRetorno(
        72,
        {
          itens: [
            {
              retornoItemId: 1,
              condicaoFisica: 'INTEGRO_COMERCIALIZAVEL',
              acaoDestino: 'DEVOLVER_ESTOQUE'
            }
          ],
          encerrarCargaSeConcluido: false
        },
        'idem-ret-conf'
      )
      .subscribe((r) => expect(r.pendenciaFinanceiraIndicada).toBeTrue());
    const retConfReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/retornos/72/conferir');
    expect(retConfReq.request.method).toBe('POST');
    expect(retConfReq.request.headers.get('Idempotency-Key')).toBe('idem-ret-conf');
    retConfReq.flush({
      id: 72,
      cargaId: 501,
      status: 'CONCLUIDO',
      pendenciaFinanceiraIndicada: true,
      cargaEncerrada: false,
      itens: []
    });

    service.encerrarCargaRetorno(501).subscribe((r) => expect(r.cargaEncerrada).toBeTrue());
    const retCloseReq = httpMock.expectOne('http://127.0.0.1:8080/api/logistica/retornos/cargas/501/encerrar');
    expect(retCloseReq.request.method).toBe('POST');
    retCloseReq.flush({ id: 72, cargaId: 501, statusCarga: 'ENCERRADA', cargaEncerrada: true, itens: [] });

    service
      .obterDashboardLogistica({ dataInicio: '2026-12-01', dataFim: '2026-12-14' })
      .subscribe((d) => expect(d.contadores.hoje).toBe(4));
    const dashReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/dashboard');
    expect(dashReq.request.params.get('dataInicio')).toBe('2026-12-01');
    expect(dashReq.request.params.get('dataFim')).toBe('2026-12-14');
    dashReq.flush({ contadores: { hoje: 4 }, series: { porDia: [], porPeriodo: [], porFilial: [], porMotorista: [], porVeiculo: [], porRegiao: [] } });

    service
      .obterIndicadoresLogistica({ dataInicio: '2026-12-01', dataFim: '2026-12-14' })
      .subscribe((ind) => expect(ind.otifPercent).toBe(92.5));
    const indReq = httpMock.expectOne((r) => r.url === 'http://127.0.0.1:8080/api/logistica/indicadores');
    expect(indReq.request.params.get('dataInicio')).toBe('2026-12-01');
    indReq.flush({ otifPercent: 92.5, totalEntregasConsideradas: 40, totalCanceladasExcluidasDenominador: 2 });

    service.listarCatalogoRelatoriosLogistica().subscribe((cat) => expect(cat.length).toBe(1));
    httpMock
      .expectOne('http://127.0.0.1:8080/api/logistica/relatorios')
      .flush([{ tipo: 'ENTREGAS_PERIODO', titulo: 'Entregas por Periodo', descricao: 'Desc' }]);

    service
      .executarRelatorioLogistico('SLA_OTIF_PERIODO', { dataInicio: '2026-12-01', status: 'ENTREGUE' })
      .subscribe((rel) => expect(rel.tipo).toBe('SLA_OTIF_PERIODO'));
    const repReq = httpMock.expectOne(
      (r) => r.url === 'http://127.0.0.1:8080/api/logistica/relatorios/SLA_OTIF_PERIODO'
    );
    expect(repReq.request.params.get('status')).toBe('ENTREGUE');
    repReq.flush({ tipo: 'SLA_OTIF_PERIODO', titulo: 'SLA', colunas: [], linhas: [], resumo: {} });

    service
      .exportarRelatorioLogistico('ENTREGAS_PERIODO', 'CSV', { dataInicio: '2026-12-01' })
      .subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const csvReq = httpMock.expectOne(
      (r) => r.url === 'http://127.0.0.1:8080/api/logistica/relatorios/ENTREGAS_PERIODO/export'
    );
    expect(csvReq.request.params.get('formato')).toBe('CSV');
    expect(csvReq.request.responseType).toBe('blob');
    csvReq.flush(new Blob(['col1;col2'], { type: 'text/csv' }));

    service
      .exportarRelatorioLogistico('ENTREGAS_PERIODO', 'PDF', { dataInicio: '2026-12-01' })
      .subscribe((blob) => expect(blob.size).toBeGreaterThan(0));
    const pdfReq = httpMock.expectOne(
      (r) => r.url === 'http://127.0.0.1:8080/api/logistica/relatorios/ENTREGAS_PERIODO/export'
    );
    expect(pdfReq.request.params.get('formato')).toBe('PDF');
    expect(pdfReq.request.responseType).toBe('blob');
    pdfReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
  });
});
