import { Injectable, inject } from '@angular/core';
import { Observable, map, switchMap, tap } from 'rxjs';

import {
  AbrirRetornoRequest,
  AdicionarOrdensCargaRequest,
  AgendamentoEntrega,
  AgendamentoListQuery,
  AjudanteLogistica,
  AprovarDivergenciaRequest,
  AtualizarCargaRequest,
  AutorizarSaidaRequest,
  BiparSeparacaoRequest,
  BloqueioCalendario,
  CalendarioAgendamentoDiaResponse,
  CalendarioAgendamentoQuery,
  CancelarAgendamentoRequest,
  CancelarCargaRequest,
  CancelarOrdemEntregaRequest,
  CancelarSeparacaoRequest,
  CargaListQuery,
  CargaResponse,
  CatalogoRelatorioItemDto,
  ChecklistSaidaResponse,
  ChegadaResponse,
  ClassificarModalidadeRequest,
  ClassificarModalidadeResponse,
  ComprovanteEntregaResponse,
  ConferenciaResponse,
  ConferirRetornoRequest,
  CriarAgendamentoRequest,
  CriarCargaRequest,
  CriarOcorrenciaRequest,
  CriarOrdemEntregaRequest,
  CriarSeparacaoRequest,
  CriarVolumeRequest,
  DashboardLogisticaQuery,
  DashboardLogisticaResponse,
  DisponibilidadeQuery,
  DisponibilidadeSlotResponse,
  DivergenciaSeparacaoResponse,
  EncerrarCargaRequest,
  EncerrarCargaResponse,
  EnderecoEstoque,
  EntregarBalcaoRequest,
  EvidenciaArquivoResponse,
  FiltroRelatorioLogistico,
  FinalizarCarregamentoRequest,
  FinalizarSeparacaoRequest,
  FormatoExportacaoRelatorio,
  GerarVolumesRequest,
  IndicadoresLogisticaResponse,
  IniciarConferenciaRequest,
  JanelaAtendimento,
  LogisticsParametrosFilial,
  MotivoOcorrencia,
  MotoristaCargaResponse,
  MotoristaLogistica,
  NotificacaoOutboxListQuery,
  NotificacaoOutboxResponse,
  OcorrenciaListQuery,
  OcorrenciaResponse,
  OrdemEntregaListQuery,
  OrdemEntregaResponse,
  PedidoPendenteLogistica,
  QuestionarioQualidadeResponse,
  ReagendarAgendamentoRequest,
  ReagendarDestinoOrdemRequest,
  RegiaoEntrega,
  RegistrarCarregamentoRequest,
  RegistrarChegadaRequest,
  RegistrarConferenciaRequest,
  RegistrarPodRequest,
  RegistrarQuestionarioRequest,
  RelatorioLogisticoResponse,
  ReordenarParadasRequest,
  RetornoListQuery,
  RetornoMercadoriaResponse,
  RomaneioConsolidadoClientesResponse,
  RotaEntrega,
  SeparacaoFilaResumoResponse,
  SeparacaoListQuery,
  SeparacaoLoteResponse,
  SepararItemRequest,
  TimelineOrdemResponse,
  TipoRelatorioLogistico,
  TratarOcorrenciaRequest,
  UploadEvidenciaBase64Request,
  UploadEvidenciaMultipartParams,
  VeiculoLogistica,
  VincularDocumentoRequest
} from '../models/logistics.models';
import { PageResponse, normalizePageResponse } from '../models/pagination.models';
import { ApiTransportService } from './api-transport.service';

const BASE = '/api/logistica';

@Injectable({ providedIn: 'root' })
export class LogisticsApiService {
  private readonly transport = inject(ApiTransportService);

  // --- Parametros da Filial & Classificacao ---

  getParametros(): Observable<LogisticsParametrosFilial> {
    return this.transport.getWithOptionalParams<LogisticsParametrosFilial>(`${BASE}/parametros`);
  }

  saveParametros(payload: Partial<LogisticsParametrosFilial>): Observable<LogisticsParametrosFilial> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<LogisticsParametrosFilial>(this.transport.config.apiUrl(`${BASE}/parametros`), payload)
      ),
      tap(() => this.transport.invalidate(`${BASE}/parametros`))
    );
  }

  classificarModalidade(payload: ClassificarModalidadeRequest): Observable<ClassificarModalidadeResponse> {
    return this.transport.postWithOptionalParams<ClassificarModalidadeResponse>(
      `${BASE}/classificar-modalidade`,
      payload
    );
  }

  // --- Frota e Equipes ---

  listVeiculos(refresh = false): Observable<VeiculoLogistica[]> {
    return this.transport.list<VeiculoLogistica>(`${BASE}/veiculos`, { refresh });
  }

  createVeiculo(payload: Partial<VeiculoLogistica>): Observable<VeiculoLogistica> {
    return this.transport.create<VeiculoLogistica>(`${BASE}/veiculos`, payload);
  }

  updateVeiculo(id: number, payload: Partial<VeiculoLogistica>): Observable<VeiculoLogistica> {
    return this.transport.update<VeiculoLogistica>(`${BASE}/veiculos`, id, payload);
  }

  deleteVeiculo(id: number): Observable<VeiculoLogistica> {
    return this.transport.patch<VeiculoLogistica>(`${BASE}/veiculos/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/veiculos`))
    );
  }

  listMotoristas(refresh = false): Observable<MotoristaLogistica[]> {
    return this.transport.list<MotoristaLogistica>(`${BASE}/motoristas`, { refresh });
  }

  createMotorista(payload: Partial<MotoristaLogistica>): Observable<MotoristaLogistica> {
    return this.transport.create<MotoristaLogistica>(`${BASE}/motoristas`, payload);
  }

  updateMotorista(id: number, payload: Partial<MotoristaLogistica>): Observable<MotoristaLogistica> {
    return this.transport.update<MotoristaLogistica>(`${BASE}/motoristas`, id, payload);
  }

  deleteMotorista(id: number): Observable<MotoristaLogistica> {
    return this.transport.patch<MotoristaLogistica>(`${BASE}/motoristas/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/motoristas`))
    );
  }

  listAjudantes(refresh = false): Observable<AjudanteLogistica[]> {
    return this.transport.list<AjudanteLogistica>(`${BASE}/ajudantes`, { refresh });
  }

  createAjudante(payload: Partial<AjudanteLogistica>): Observable<AjudanteLogistica> {
    return this.transport.create<AjudanteLogistica>(`${BASE}/ajudantes`, payload);
  }

  updateAjudante(id: number, payload: Partial<AjudanteLogistica>): Observable<AjudanteLogistica> {
    return this.transport.update<AjudanteLogistica>(`${BASE}/ajudantes`, id, payload);
  }

  deleteAjudante(id: number): Observable<AjudanteLogistica> {
    return this.transport.patch<AjudanteLogistica>(`${BASE}/ajudantes/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/ajudantes`))
    );
  }

  // --- Regioes, Rotas e Enderecamento Fisico ---

  listRegioes(refresh = false): Observable<RegiaoEntrega[]> {
    return this.transport.list<RegiaoEntrega>(`${BASE}/regioes`, { refresh });
  }

  createRegiao(payload: Partial<RegiaoEntrega>): Observable<RegiaoEntrega> {
    return this.transport.create<RegiaoEntrega>(`${BASE}/regioes`, payload);
  }

  updateRegiao(id: number, payload: Partial<RegiaoEntrega>): Observable<RegiaoEntrega> {
    return this.transport.update<RegiaoEntrega>(`${BASE}/regioes`, id, payload);
  }

  deleteRegiao(id: number): Observable<RegiaoEntrega> {
    return this.transport.patch<RegiaoEntrega>(`${BASE}/regioes/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/regioes`))
    );
  }

  listRotas(refresh = false): Observable<RotaEntrega[]> {
    return this.transport.list<RotaEntrega>(`${BASE}/rotas`, { refresh });
  }

  createRota(payload: Partial<RotaEntrega>): Observable<RotaEntrega> {
    return this.transport.create<RotaEntrega>(`${BASE}/rotas`, payload);
  }

  updateRota(id: number, payload: Partial<RotaEntrega>): Observable<RotaEntrega> {
    return this.transport.update<RotaEntrega>(`${BASE}/rotas`, id, payload);
  }

  deleteRota(id: number): Observable<RotaEntrega> {
    return this.transport.patch<RotaEntrega>(`${BASE}/rotas/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/rotas`))
    );
  }

  listEnderecosEstoque(refresh = false): Observable<EnderecoEstoque[]> {
    return this.transport.list<EnderecoEstoque>(`${BASE}/enderecos-estoque`, { refresh });
  }

  createEnderecoEstoque(payload: Partial<EnderecoEstoque>): Observable<EnderecoEstoque> {
    return this.transport.create<EnderecoEstoque>(`${BASE}/enderecos-estoque`, payload);
  }

  updateEnderecoEstoque(id: number, payload: Partial<EnderecoEstoque>): Observable<EnderecoEstoque> {
    return this.transport.update<EnderecoEstoque>(`${BASE}/enderecos-estoque`, id, payload);
  }

  deleteEnderecoEstoque(id: number): Observable<EnderecoEstoque> {
    return this.transport.patch<EnderecoEstoque>(`${BASE}/enderecos-estoque/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/enderecos-estoque`))
    );
  }

  // --- Janelas, Bloqueios e Motivos de Ocorrencia ---

  listJanelas(refresh = false): Observable<JanelaAtendimento[]> {
    return this.transport.list<JanelaAtendimento>(`${BASE}/janelas`, { refresh });
  }

  createJanela(payload: Partial<JanelaAtendimento>): Observable<JanelaAtendimento> {
    return this.transport.create<JanelaAtendimento>(`${BASE}/janelas`, payload);
  }

  updateJanela(id: number, payload: Partial<JanelaAtendimento>): Observable<JanelaAtendimento> {
    return this.transport.update<JanelaAtendimento>(`${BASE}/janelas`, id, payload);
  }

  deleteJanela(id: number): Observable<JanelaAtendimento> {
    return this.transport.patch<JanelaAtendimento>(`${BASE}/janelas/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/janelas`))
    );
  }

  listBloqueios(refresh = false): Observable<BloqueioCalendario[]> {
    return this.transport.list<BloqueioCalendario>(`${BASE}/bloqueios`, { refresh });
  }

  createBloqueio(payload: Partial<BloqueioCalendario>): Observable<BloqueioCalendario> {
    return this.transport.create<BloqueioCalendario>(`${BASE}/bloqueios`, payload);
  }

  updateBloqueio(id: number, payload: Partial<BloqueioCalendario>): Observable<BloqueioCalendario> {
    return this.transport.update<BloqueioCalendario>(`${BASE}/bloqueios`, id, payload);
  }

  deleteBloqueio(id: number): Observable<unknown> {
    return this.transport.delete(`${BASE}/bloqueios/${id}`).pipe(
      tap(() => this.transport.invalidate(`${BASE}/bloqueios`))
    );
  }

  listMotivosOcorrencia(refresh = false): Observable<MotivoOcorrencia[]> {
    return this.transport.list<MotivoOcorrencia>(`${BASE}/motivos-ocorrencia`, { refresh });
  }

  createMotivoOcorrencia(payload: Partial<MotivoOcorrencia>): Observable<MotivoOcorrencia> {
    return this.transport.create<MotivoOcorrencia>(`${BASE}/motivos-ocorrencia`, payload);
  }

  updateMotivoOcorrencia(id: number, payload: Partial<MotivoOcorrencia>): Observable<MotivoOcorrencia> {
    return this.transport.update<MotivoOcorrencia>(`${BASE}/motivos-ocorrencia`, id, payload);
  }

  deleteMotivoOcorrencia(id: number): Observable<MotivoOcorrencia> {
    return this.transport.patch<MotivoOcorrencia>(`${BASE}/motivos-ocorrencia/${id}/desativar`, {}).pipe(
      tap(() => this.transport.invalidate(`${BASE}/motivos-ocorrencia`))
    );
  }

  // --- Disponibilidade, Pedidos Pendentes e Agendamentos ---

  consultarDisponibilidade(query: DisponibilidadeQuery = {}): Observable<DisponibilidadeSlotResponse[]> {
    const params = this.transport.buildParams({
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      regiaoId: query.regiaoId != null ? String(query.regiaoId) : undefined,
      modalidade: query.modalidade || undefined
    });
    return this.transport
      .getWithOptionalParams<DisponibilidadeSlotResponse[]>(`${BASE}/disponibilidade`, params)
      .pipe(map((res) => (Array.isArray(res) ? res : [])));
  }

  listarPedidosPendentes(
    query: { q?: string; vendaId?: number; clienteId?: number } = {}
  ): Observable<PedidoPendenteLogistica[]> {
    const params = this.transport.buildParams({
      q: query.q,
      vendaId: query.vendaId != null ? String(query.vendaId) : undefined,
      clienteId: query.clienteId != null ? String(query.clienteId) : undefined
    });
    return this.transport
      .getWithOptionalParams<PedidoPendenteLogistica[] | PageResponse<PedidoPendenteLogistica>>(
        `${BASE}/pedidos-pendentes`,
        params
      )
      .pipe(map((res) => (Array.isArray(res) ? res : normalizePageResponse<PedidoPendenteLogistica>(res).content)));
  }

  listarAgendamentos(query: AgendamentoListQuery = {}): Observable<AgendamentoEntrega[]> {
    const params = this.transport.buildParams({
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      regiaoId: query.regiaoId != null ? String(query.regiaoId) : undefined,
      vendaId: query.vendaId != null ? String(query.vendaId) : undefined,
      clienteId: query.clienteId != null ? String(query.clienteId) : undefined,
      status: query.status || undefined,
      modalidade: query.modalidade || undefined,
      q: query.q || undefined
    });
    return this.transport
      .getWithOptionalParams<AgendamentoEntrega[] | PageResponse<AgendamentoEntrega>>(
        `${BASE}/agendamentos`,
        params
      )
      .pipe(map((res) => (Array.isArray(res) ? res : normalizePageResponse<AgendamentoEntrega>(res).content)));
  }

  listarAgendamentosPorVenda(vendaId: number): Observable<AgendamentoEntrega[]> {
    const params = this.transport.buildParams({ vendaId: String(vendaId) });
    return this.transport
      .getWithOptionalParams<AgendamentoEntrega[] | PageResponse<AgendamentoEntrega>>(
        `${BASE}/agendamentos`,
        params
      )
      .pipe(map((res) => (Array.isArray(res) ? res : normalizePageResponse<AgendamentoEntrega>(res).content)));
  }

  listarAgendamentosPorCliente(clienteId: number): Observable<AgendamentoEntrega[]> {
    const params = this.transport.buildParams({ clienteId: String(clienteId) });
    return this.transport
      .getWithOptionalParams<AgendamentoEntrega[] | PageResponse<AgendamentoEntrega>>(
        `${BASE}/agendamentos`,
        params
      )
      .pipe(map((res) => (Array.isArray(res) ? res : normalizePageResponse<AgendamentoEntrega>(res).content)));
  }

  obterAgendamento(id: number): Observable<AgendamentoEntrega> {
    return this.transport.getById<AgendamentoEntrega>(`${BASE}/agendamentos`, id);
  }

  criarAgendamento(
    payload: CriarAgendamentoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<AgendamentoEntrega> {
    return this.transport.postWithIdempotency<AgendamentoEntrega>(`${BASE}/agendamentos`, payload, idempotencyKey).pipe(
      tap(() => {
        this.transport.invalidate(`${BASE}/agendamentos`);
        this.transport.invalidate(`${BASE}/pedidos-pendentes`);
        this.transport.invalidate(`${BASE}/disponibilidade`);
      })
    );
  }

  calendarioAgendamentos(query: CalendarioAgendamentoQuery = {}): Observable<CalendarioAgendamentoDiaResponse[]> {
    const params = this.transport.buildParams({
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      regiaoId: query.regiaoId != null ? String(query.regiaoId) : undefined
    });
    return this.transport
      .getWithOptionalParams<CalendarioAgendamentoDiaResponse[]>(`${BASE}/agendamentos/calendario`, params)
      .pipe(map((res) => (Array.isArray(res) ? res : [])));
  }

  reagendarAgendamento(id: number, payload: ReagendarAgendamentoRequest): Observable<AgendamentoEntrega> {
    return this.transport
      .postWithOptionalParams<AgendamentoEntrega>(`${BASE}/agendamentos/${id}/reagendar`, payload)
      .pipe(
        tap(() => {
          this.transport.invalidate(`${BASE}/agendamentos`);
          this.transport.invalidate(`${BASE}/disponibilidade`);
        })
      );
  }

  cancelarAgendamento(id: number, payload: CancelarAgendamentoRequest = {}): Observable<AgendamentoEntrega> {
    return this.transport
      .postWithOptionalParams<AgendamentoEntrega>(`${BASE}/agendamentos/${id}/cancelar`, payload)
      .pipe(
        tap(() => {
          this.transport.invalidate(`${BASE}/agendamentos`);
          this.transport.invalidate(`${BASE}/pedidos-pendentes`);
          this.transport.invalidate(`${BASE}/disponibilidade`);
        })
      );
  }

  // --- Lote 2: Separacao (Picking), Conferencia e Retirada no Balcao ---

  listarFilasSeparacao(): Observable<SeparacaoFilaResumoResponse[]> {
    return this.transport
      .getWithOptionalParams<SeparacaoFilaResumoResponse[]>(`${BASE}/separacoes/filas`)
      .pipe(map((res) => (Array.isArray(res) ? res : [])));
  }

  listarSeparacoes(query: SeparacaoListQuery = {}): Observable<PageResponse<SeparacaoLoteResponse>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      modalidadeCanal: query.modalidadeCanal || undefined,
      tipoLote: query.tipoLote || undefined,
      separadorId: query.separadorId != null ? String(query.separadorId) : undefined,
      prioridade: query.prioridade != null ? String(query.prioridade) : undefined,
      vendaId: query.vendaId != null ? String(query.vendaId) : undefined,
      numeroPedido: query.numeroPedido || undefined,
      clienteId: query.clienteId != null ? String(query.clienteId) : undefined,
      clienteNome: query.clienteNome || undefined,
      produtoId: query.produtoId != null ? String(query.produtoId) : undefined,
      codigoBarras: query.codigoBarras || undefined,
      dataVendaInicio: query.dataVendaInicio || undefined,
      dataVendaFim: query.dataVendaFim || undefined,
      dataEntregaInicio: query.dataEntregaInicio || undefined,
      dataEntregaFim: query.dataEntregaFim || undefined,
      localizacao: query.localizacao || undefined,
      q: query.q || undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<SeparacaoLoteResponse[] | PageResponse<SeparacaoLoteResponse>>(
        `${BASE}/separacoes`,
        params
      )
      .pipe(map((res) => normalizePageResponse<SeparacaoLoteResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  obterSeparacao(id: number): Observable<SeparacaoLoteResponse> {
    return this.transport.getById<SeparacaoLoteResponse>(`${BASE}/separacoes`, id);
  }

  criarSeparacao(
    payload: CriarSeparacaoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithIdempotency<SeparacaoLoteResponse>(`${BASE}/separacoes`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  liberarSeparacao(id: number): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(`${BASE}/separacoes/${id}/liberar`, {})
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  iniciarSeparacao(id: number, separadorUsuarioId?: number | null): Observable<SeparacaoLoteResponse> {
    const params = this.transport.buildParams({
      separadorUsuarioId: separadorUsuarioId != null ? String(separadorUsuarioId) : undefined
    });
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(`${BASE}/separacoes/${id}/iniciar`, {}, params)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  separarItem(loteId: number, itemId: number, payload: SepararItemRequest): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(
        `${BASE}/separacoes/${loteId}/itens/${itemId}/separar`,
        payload
      )
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  biparSeparacao(loteId: number, payload: BiparSeparacaoRequest): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(`${BASE}/separacoes/${loteId}/bipar`, payload)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  finalizarSeparacao(loteId: number, payload: FinalizarSeparacaoRequest = {}): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(`${BASE}/separacoes/${loteId}/finalizar`, payload)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  cancelarSeparacao(loteId: number, payload: CancelarSeparacaoRequest): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithOptionalParams<SeparacaoLoteResponse>(`${BASE}/separacoes/${loteId}/cancelar`, payload)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  entregarBalcaoSeparacao(
    loteId: number,
    payload: EntregarBalcaoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<SeparacaoLoteResponse> {
    return this.transport
      .postWithIdempotency<SeparacaoLoteResponse>(
        `${BASE}/separacoes/${loteId}/entregar-balcao`,
        payload,
        idempotencyKey
      )
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  baixarPdfSeparacao(loteId: number): Observable<Blob> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${BASE}/separacoes/${loteId}/pdf`), {
          responseType: 'blob'
        })
      )
    );
  }

  iniciarConferencia(
    loteId: number,
    payload: IniciarConferenciaRequest = {},
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<ConferenciaResponse> {
    return this.transport
      .postWithIdempotency<ConferenciaResponse>(
        `${BASE}/separacoes/${loteId}/conferencia/iniciar`,
        payload,
        idempotencyKey
      )
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  obterConferenciaDoLote(loteId: number): Observable<ConferenciaResponse> {
    return this.transport.getWithOptionalParams<ConferenciaResponse>(`${BASE}/separacoes/${loteId}/conferencia`);
  }

  obterConferencia(conferenciaId: number): Observable<ConferenciaResponse> {
    return this.transport.getById<ConferenciaResponse>(`${BASE}/conferencias`, conferenciaId);
  }

  registrarConferencia(
    conferenciaId: number,
    payload: RegistrarConferenciaRequest
  ): Observable<ConferenciaResponse> {
    return this.transport
      .postWithOptionalParams<ConferenciaResponse>(`${BASE}/conferencias/${conferenciaId}/registrar`, payload)
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  aprovarDivergenciaSeparacao(
    divergenciaId: number,
    payload: AprovarDivergenciaRequest
  ): Observable<DivergenciaSeparacaoResponse> {
    return this.transport
      .postWithOptionalParams<DivergenciaSeparacaoResponse>(
        `${BASE}/divergencias/${divergenciaId}/aprovar`,
        payload
      )
      .pipe(tap(() => this.invalidateSeparacoes()));
  }

  private invalidateSeparacoes(): void {
    this.transport.invalidate(`${BASE}/separacoes`);
    this.transport.invalidate(`${BASE}/agendamentos`);
  }

  // --- Lote 3: Ordens de Entrega ---

  listarOrdensEntrega(query: OrdemEntregaListQuery = {}): Observable<PageResponse<OrdemEntregaResponse>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      clienteId: query.clienteId != null ? String(query.clienteId) : undefined,
      vendaId: query.vendaId != null ? String(query.vendaId) : undefined,
      agendamentoId: query.agendamentoId != null ? String(query.agendamentoId) : undefined,
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined,
      q: query.q || undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<OrdemEntregaResponse[] | PageResponse<OrdemEntregaResponse>>(
        `${BASE}/ordens-entrega`,
        params
      )
      .pipe(map((res) => normalizePageResponse<OrdemEntregaResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  obterOrdemEntrega(id: number): Observable<OrdemEntregaResponse> {
    return this.transport.getById<OrdemEntregaResponse>(`${BASE}/ordens-entrega`, id);
  }

  obterOrdemEntregaPorQr(token: string): Observable<OrdemEntregaResponse> {
    return this.transport.getWithOptionalParams<OrdemEntregaResponse>(
      `${BASE}/ordens-entrega/qr/${encodeURIComponent(token.trim())}`
    );
  }

  gerarOrdemEntrega(
    payload: CriarOrdemEntregaRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<OrdemEntregaResponse> {
    return this.transport
      .postWithIdempotency<OrdemEntregaResponse>(`${BASE}/ordens-entrega`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  gerarVolumesOrdem(ordemId: number, payload: GerarVolumesRequest): Observable<OrdemEntregaResponse> {
    return this.transport
      .postWithOptionalParams<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/volumes/gerar`, payload)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  adicionarVolumeOrdem(ordemId: number, payload: CriarVolumeRequest): Observable<OrdemEntregaResponse> {
    return this.transport
      .postWithOptionalParams<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/volumes`, payload)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  removerVolumeOrdem(ordemId: number, volumeId: number): Observable<OrdemEntregaResponse> {
    return this.transport
      .delete<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/volumes/${volumeId}`)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  vincularDocumentoOrdem(ordemId: number, payload: VincularDocumentoRequest): Observable<OrdemEntregaResponse> {
    return this.transport
      .postWithOptionalParams<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/documentos`, payload)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  removerDocumentoOrdem(ordemId: number, docId: number): Observable<OrdemEntregaResponse> {
    return this.transport
      .delete<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/documentos/${docId}`)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  reagendarDestinoOrdem(
    ordemId: number,
    payload: ReagendarDestinoOrdemRequest
  ): Observable<OrdemEntregaResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<OrdemEntregaResponse>(
          this.transport.config.apiUrl(`${BASE}/ordens-entrega/${ordemId}/reagendar-destino`),
          payload
        )
      ),
      tap(() => this.invalidateOrdensEntrega())
    );
  }

  cancelarOrdemEntrega(
    ordemId: number,
    payload: CancelarOrdemEntregaRequest
  ): Observable<OrdemEntregaResponse> {
    return this.transport
      .postWithOptionalParams<OrdemEntregaResponse>(`${BASE}/ordens-entrega/${ordemId}/cancelar`, payload)
      .pipe(tap(() => this.invalidateOrdensEntrega()));
  }

  baixarPdfOrdemEntrega(ordemId: number): Observable<Blob> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${BASE}/ordens-entrega/${ordemId}/pdf`), {
          responseType: 'blob'
        })
      )
    );
  }

  // --- Lote 3: Cargas, Romaneios e Expedicao ---

  listarCargas(query: CargaListQuery = {}): Observable<PageResponse<CargaResponse>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      veiculoId: query.veiculoId != null ? String(query.veiculoId) : undefined,
      motoristaId: query.motoristaId != null ? String(query.motoristaId) : undefined,
      rotaId: query.rotaId != null ? String(query.rotaId) : undefined,
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined,
      q: query.q || undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<CargaResponse[] | PageResponse<CargaResponse>>(`${BASE}/cargas`, params)
      .pipe(map((res) => normalizePageResponse<CargaResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  obterCarga(id: number): Observable<CargaResponse> {
    return this.transport.getById<CargaResponse>(`${BASE}/cargas`, id);
  }

  criarCarga(
    payload: CriarCargaRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<CargaResponse> {
    return this.transport
      .postWithIdempotency<CargaResponse>(`${BASE}/cargas`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateCargas()));
  }

  atualizarCarga(id: number, payload: AtualizarCargaRequest): Observable<CargaResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<CargaResponse>(this.transport.config.apiUrl(`${BASE}/cargas/${id}`), payload)
      ),
      tap(() => this.invalidateCargas())
    );
  }

  adicionarOrdensCarga(id: number, payload: AdicionarOrdensCargaRequest): Observable<CargaResponse> {
    return this.transport
      .postWithOptionalParams<CargaResponse>(`${BASE}/cargas/${id}/ordens`, payload)
      .pipe(tap(() => this.invalidateCargas()));
  }

  removerOrdemCarga(id: number, ordemId: number): Observable<CargaResponse> {
    return this.transport
      .delete<CargaResponse>(`${BASE}/cargas/${id}/ordens/${ordemId}`)
      .pipe(tap(() => this.invalidateCargas()));
  }

  reordenarParadasCarga(id: number, payload: ReordenarParadasRequest): Observable<CargaResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<CargaResponse>(
          this.transport.config.apiUrl(`${BASE}/cargas/${id}/paradas/reordenar`),
          payload
        )
      ),
      tap(() => this.invalidateCargas())
    );
  }

  cancelarCarga(id: number, payload: CancelarCargaRequest): Observable<CargaResponse> {
    return this.transport
      .postWithOptionalParams<CargaResponse>(`${BASE}/cargas/${id}/cancelar`, payload)
      .pipe(tap(() => this.invalidateCargas()));
  }

  obterRomaneioPorCliente(id: number): Observable<RomaneioConsolidadoClientesResponse> {
    return this.transport.getWithOptionalParams<RomaneioConsolidadoClientesResponse>(
      `${BASE}/cargas/${id}/romaneio-clientes`
    );
  }

  baixarPdfRomaneio(id: number, agruparPorCliente = false): Observable<Blob> {
    const params = this.transport.buildParams({ agruparPorCliente });
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${BASE}/cargas/${id}/romaneio/pdf`), {
          params,
          responseType: 'blob'
        })
      )
    );
  }

  baixarPdfCarregamentoLifo(id: number): Observable<Blob> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${BASE}/cargas/${id}/carregamento/pdf`), {
          responseType: 'blob'
        })
      )
    );
  }

  avaliarChecklistSaida(id: number): Observable<ChecklistSaidaResponse> {
    return this.transport.getWithOptionalParams<ChecklistSaidaResponse>(`${BASE}/cargas/${id}/checklist-saida`);
  }

  iniciarCarregamentoCarga(id: number): Observable<CargaResponse> {
    return this.transport
      .postWithOptionalParams<CargaResponse>(`${BASE}/cargas/${id}/carregamento/iniciar`, {})
      .pipe(tap(() => this.invalidateCargas()));
  }

  registrarCarregamentoCarga(
    id: number,
    payload: RegistrarCarregamentoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<CargaResponse> {
    return this.transport
      .postWithIdempotency<CargaResponse>(
        `${BASE}/cargas/${id}/carregamento/registrar`,
        payload,
        idempotencyKey
      )
      .pipe(tap(() => this.invalidateCargas()));
  }

  finalizarCarregamentoCarga(
    id: number,
    payload: FinalizarCarregamentoRequest = {}
  ): Observable<CargaResponse> {
    return this.transport
      .postWithOptionalParams<CargaResponse>(`${BASE}/cargas/${id}/carregamento/finalizar`, payload)
      .pipe(tap(() => this.invalidateCargas()));
  }

  autorizarSaidaCarga(
    id: number,
    payload: AutorizarSaidaRequest = {},
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<CargaResponse> {
    return this.transport
      .postWithIdempotency<CargaResponse>(`${BASE}/cargas/${id}/autorizar-saida`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateCargas()));
  }

  // --- Lote 4: Transporte, Timeline Cronologica, Evidencias LGPD, POD, Qualidade e Notificacoes Outbox ---

  obterTimelineOrdem(ordemId: number): Observable<TimelineOrdemResponse> {
    return this.transport.getWithOptionalParams<TimelineOrdemResponse>(
      `${BASE}/transporte/ordens/${ordemId}/timeline`
    );
  }

  listarMinhasCargasMotorista(): Observable<MotoristaCargaResponse[]> {
    return this.transport
      .getWithOptionalParams<MotoristaCargaResponse[]>(`${BASE}/transporte/motorista/minhas-cargas`)
      .pipe(map((res) => (Array.isArray(res) ? res : [])));
  }

  registrarChegadaOrdem(
    ordemId: number,
    payload: RegistrarChegadaRequest = {},
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<ChegadaResponse> {
    return this.transport
      .postWithIdempotency<ChegadaResponse>(
        `${BASE}/transporte/ordens/${ordemId}/chegada`,
        payload,
        idempotencyKey
      )
      .pipe(tap(() => this.invalidateTransporte()));
  }

  uploadEvidenciaMultipart(
    arquivo: Blob | File,
    params: UploadEvidenciaMultipartParams,
    fileName?: string
  ): Observable<EvidenciaArquivoResponse> {
    const formData = new FormData();
    const resolvedName =
      fileName ||
      (arquivo instanceof File && arquivo.name ? arquivo.name : `evidencia-${Date.now()}.png`);
    formData.append('arquivo', arquivo, resolvedName);
    formData.append('tipoEvidencia', params.tipoEvidencia);
    if (params.referenciaTipo) {
      formData.append('referenciaTipo', params.referenciaTipo);
    }
    if (params.referenciaId != null) {
      formData.append('referenciaId', String(params.referenciaId));
    }
    if (params.retencaoDias != null) {
      formData.append('retencaoDias', String(params.retencaoDias));
    }
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<EvidenciaArquivoResponse>(
          this.transport.config.apiUrl(`${BASE}/transporte/evidencias`),
          formData
        )
      )
    );
  }

  uploadEvidenciaBase64(payload: UploadEvidenciaBase64Request): Observable<EvidenciaArquivoResponse> {
    return this.transport.postWithOptionalParams<EvidenciaArquivoResponse>(
      `${BASE}/transporte/evidencias`,
      payload
    );
  }

  baixarEvidenciaConteudo(evidenciaId: number): Observable<Blob> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(
          this.transport.config.apiUrl(`${BASE}/transporte/evidencias/${evidenciaId}/conteudo`),
          { responseType: 'blob' }
        )
      )
    );
  }

  registrarPodOrdem(
    ordemId: number,
    payload: RegistrarPodRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<ComprovanteEntregaResponse> {
    return this.transport
      .postWithIdempotency<ComprovanteEntregaResponse>(
        `${BASE}/transporte/ordens/${ordemId}/pod`,
        payload,
        idempotencyKey
      )
      .pipe(tap(() => this.invalidateTransporte()));
  }

  registrarQualidadeOrdem(
    ordemId: number,
    payload: RegistrarQuestionarioRequest
  ): Observable<QuestionarioQualidadeResponse> {
    return this.transport
      .postWithOptionalParams<QuestionarioQualidadeResponse>(
        `${BASE}/transporte/ordens/${ordemId}/qualidade`,
        payload
      )
      .pipe(tap(() => this.invalidateTransporte()));
  }

  encerrarCargaTransporte(
    cargaId: number,
    payload: EncerrarCargaRequest = {}
  ): Observable<EncerrarCargaResponse> {
    return this.transport
      .postWithOptionalParams<EncerrarCargaResponse>(
        `${BASE}/transporte/cargas/${cargaId}/encerrar`,
        payload
      )
      .pipe(tap(() => this.invalidateTransporte()));
  }

  listarNotificacoesLogistica(
    query: NotificacaoOutboxListQuery = {}
  ): Observable<PageResponse<NotificacaoOutboxResponse>> {
    const params = this.transport.buildParams({
      eventoTipo: query.eventoTipo || undefined,
      canal: query.canal || undefined,
      status: query.status || undefined,
      referenciaTipo: query.referenciaTipo || undefined,
      referenciaId: query.referenciaId != null ? String(query.referenciaId) : undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<NotificacaoOutboxResponse[] | PageResponse<NotificacaoOutboxResponse>>(
        `${BASE}/notificacoes`,
        params
      )
      .pipe(map((res) => normalizePageResponse<NotificacaoOutboxResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  // --- Lote 5: Ocorrencias, Retornos de Mercadoria, Dashboard, Indicadores e 20 Relatorios ---

  listarOcorrencias(query: OcorrenciaListQuery = {}): Observable<PageResponse<OcorrenciaResponse>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      tipoCodigo: query.tipoCodigo || undefined,
      encaminhamento: query.encaminhamento || undefined,
      ordemEntregaId: query.ordemEntregaId != null ? String(query.ordemEntregaId) : undefined,
      cargaId: query.cargaId != null ? String(query.cargaId) : undefined,
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined,
      q: query.q || undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<OcorrenciaResponse[] | PageResponse<OcorrenciaResponse>>(
        `${BASE}/ocorrencias`,
        params
      )
      .pipe(map((res) => normalizePageResponse<OcorrenciaResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  obterOcorrencia(id: number): Observable<OcorrenciaResponse> {
    return this.transport.getById<OcorrenciaResponse>(`${BASE}/ocorrencias`, id);
  }

  criarOcorrencia(
    payload: CriarOcorrenciaRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<OcorrenciaResponse> {
    return this.transport
      .postWithIdempotency<OcorrenciaResponse>(`${BASE}/ocorrencias`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateOcorrenciasRetornos()));
  }

  tratarOcorrencia(id: number, payload: TratarOcorrenciaRequest): Observable<OcorrenciaResponse> {
    return this.transport
      .postWithOptionalParams<OcorrenciaResponse>(`${BASE}/ocorrencias/${id}/tratar`, payload)
      .pipe(tap(() => this.invalidateOcorrenciasRetornos()));
  }

  listarRetornos(query: RetornoListQuery = {}): Observable<PageResponse<RetornoMercadoriaResponse>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      cargaId: query.cargaId != null ? String(query.cargaId) : undefined,
      ordemEntregaId: query.ordemEntregaId != null ? String(query.ordemEntregaId) : undefined,
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined,
      page: query.page != null ? String(query.page) : undefined,
      size: query.size != null ? String(query.size) : undefined,
      sort: query.sort || undefined
    });
    return this.transport
      .getWithOptionalParams<RetornoMercadoriaResponse[] | PageResponse<RetornoMercadoriaResponse>>(
        `${BASE}/retornos`,
        params
      )
      .pipe(map((res) => normalizePageResponse<RetornoMercadoriaResponse>(res, query.page ?? 0, query.size ?? 20)));
  }

  obterRetorno(id: number): Observable<RetornoMercadoriaResponse> {
    return this.transport.getById<RetornoMercadoriaResponse>(`${BASE}/retornos`, id);
  }

  abrirRetorno(
    payload: AbrirRetornoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<RetornoMercadoriaResponse> {
    return this.transport
      .postWithIdempotency<RetornoMercadoriaResponse>(`${BASE}/retornos`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateOcorrenciasRetornos()));
  }

  conferirRetorno(
    id: number,
    payload: ConferirRetornoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<RetornoMercadoriaResponse> {
    return this.transport
      .postWithIdempotency<RetornoMercadoriaResponse>(`${BASE}/retornos/${id}/conferir`, payload, idempotencyKey)
      .pipe(tap(() => this.invalidateOcorrenciasRetornos()));
  }

  encerrarCargaRetorno(cargaId: number): Observable<RetornoMercadoriaResponse> {
    return this.transport
      .postWithOptionalParams<RetornoMercadoriaResponse>(`${BASE}/retornos/cargas/${cargaId}/encerrar`, {})
      .pipe(tap(() => this.invalidateOcorrenciasRetornos()));
  }

  obterDashboardLogistica(query: DashboardLogisticaQuery = {}): Observable<DashboardLogisticaResponse> {
    const params = this.transport.buildParams({
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined
    });
    return this.transport.getWithOptionalParams<DashboardLogisticaResponse>(`${BASE}/dashboard`, params);
  }

  obterIndicadoresLogistica(query: DashboardLogisticaQuery = {}): Observable<IndicadoresLogisticaResponse> {
    const params = this.transport.buildParams({
      dataInicio: query.dataInicio || undefined,
      dataFim: query.dataFim || undefined
    });
    return this.transport.getWithOptionalParams<IndicadoresLogisticaResponse>(`${BASE}/indicadores`, params);
  }

  listarCatalogoRelatoriosLogistica(): Observable<CatalogoRelatorioItemDto[]> {
    return this.transport
      .getWithOptionalParams<CatalogoRelatorioItemDto[]>(`${BASE}/relatorios`)
      .pipe(map((res) => (Array.isArray(res) ? res : [])));
  }

  executarRelatorioLogistico(
    tipo: TipoRelatorioLogistico,
    filtro: FiltroRelatorioLogistico = {}
  ): Observable<RelatorioLogisticoResponse> {
    const params = this.buildRelatorioParams(filtro);
    return this.transport.getWithOptionalParams<RelatorioLogisticoResponse>(
      `${BASE}/relatorios/${encodeURIComponent(tipo)}`,
      params
    );
  }

  exportarRelatorioLogistico(
    tipo: TipoRelatorioLogistico,
    formato: FormatoExportacaoRelatorio = 'CSV',
    filtro: FiltroRelatorioLogistico = {}
  ): Observable<Blob> {
    const params = this.buildRelatorioParams(filtro, formato);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(
          this.transport.config.apiUrl(`${BASE}/relatorios/${encodeURIComponent(tipo)}/export`),
          {
            params,
            responseType: 'blob'
          }
        )
      )
    );
  }

  private buildRelatorioParams(filtro: FiltroRelatorioLogistico, formato?: FormatoExportacaoRelatorio) {
    return this.transport.buildParams({
      formato: formato || undefined,
      dataInicio: filtro.dataInicio || undefined,
      dataFim: filtro.dataFim || undefined,
      clienteId: filtro.clienteId != null ? String(filtro.clienteId) : undefined,
      motoristaId: filtro.motoristaId != null ? String(filtro.motoristaId) : undefined,
      veiculoId: filtro.veiculoId != null ? String(filtro.veiculoId) : undefined,
      regiaoId: filtro.regiaoId != null ? String(filtro.regiaoId) : undefined,
      status: filtro.status || undefined
    });
  }

  private invalidateOrdensEntrega(): void {
    this.transport.invalidate(`${BASE}/ordens-entrega`);
    this.transport.invalidate(`${BASE}/cargas`);
    this.transport.invalidate(`${BASE}/separacoes`);
    this.transport.invalidate(`${BASE}/agendamentos`);
  }

  private invalidateCargas(): void {
    this.transport.invalidate(`${BASE}/cargas`);
    this.transport.invalidate(`${BASE}/ordens-entrega`);
  }

  private invalidateTransporte(): void {
    this.transport.invalidate(`${BASE}/transporte`);
    this.transport.invalidate(`${BASE}/cargas`);
    this.transport.invalidate(`${BASE}/ordens-entrega`);
    this.transport.invalidate(`${BASE}/agendamentos`);
    this.transport.invalidate(`${BASE}/notificacoes`);
  }

  private invalidateOcorrenciasRetornos(): void {
    this.transport.invalidate(`${BASE}/ocorrencias`);
    this.transport.invalidate(`${BASE}/retornos`);
    this.transport.invalidate(`${BASE}/ordens-entrega`);
    this.transport.invalidate(`${BASE}/cargas`);
    this.transport.invalidate(`${BASE}/agendamentos`);
    this.transport.invalidate(`${BASE}/notificacoes`);
    this.transport.invalidate(`${BASE}/dashboard`);
    this.transport.invalidate(`${BASE}/indicadores`);
  }
}
