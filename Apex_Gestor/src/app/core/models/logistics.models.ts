export type ModalidadeEntrega = 'RETIRADA_IMEDIATA' | 'RETIRADA_EXPEDICAO' | 'ENTREGA_DOMICILIO';

export type StatusVeiculo = 'DISPONIVEL' | 'EM_ROTA' | 'MANUTENCAO' | 'INATIVO';
export type TipoVeiculo =
  | 'MOTO'
  | 'UTILITARIO'
  | 'VAN'
  | 'CAMINHAO_TOCO'
  | 'CAMINHAO_TRUCK'
  | 'CARRETA'
  | 'TERCEIRO';

export type StatusAgendamento =
  | 'AGENDADO'
  | 'REAGENDADO'
  | 'EM_SEPARACAO'
  | 'PRONTO_RETIRADA'
  | 'EM_ROTA'
  | 'CONCLUIDO'
  | 'CANCELADO';

export type PoliticaEstoqueLogistica = 'BAIXA_CAIXA_COM_CUSTODIA' | 'BAIXA_NA_EXPEDICAO';

export interface LogisticsParametrosFilial {
  id?: number;
  empresaId?: number;
  filialId?: number;
  politicaEstoque: PoliticaEstoqueLogistica | string;
  reservarPreCaixa: boolean;
  exigirConferenciaCega: boolean;
  bloquearSobrecargaVeiculo: boolean;
  toleranciaSobrecargaPct: number;
  permitirAgendamentoParcial: boolean;
  prazoMinimoHorasAgendamento: number;
  prazoValidadeRetiradaDias: number;
  slaSeparacaoMinutos: number;
  slaExpedicaoMinutos: number;
  pesoLimiteRetiradaImediataKg: number;
  volumeLimiteRetiradaImediataM3: number;
  criadoEm?: string;
  atualizadoEm?: string;
}

export interface ClassificarModalidadeItemRequest {
  produtoId: number;
  quantidade: number;
  modalidadeSolicitada?: ModalidadeEntrega | null;
}

export interface ClassificarModalidadeRequest {
  clienteSolicitaEntrega?: boolean;
  itens: ClassificarModalidadeItemRequest[];
}

export interface ClassificarModalidadeItemResponse {
  produtoId: number;
  descricao: string;
  quantidade: number;
  modalidadeSugerida: ModalidadeEntrega;
  modalidadesPermitidas: ModalidadeEntrega[];
  motivo: string;
  pesoTotalKg: number;
  volumeTotalM3: number;
  saldoVendavel: number;
  exigeExpedicao: boolean;
  disponivelAreaVenda: boolean;
}

export interface ClassificarModalidadeResponse {
  modalidadeDominante: ModalidadeEntrega;
  pedidoHibrido: boolean;
  pesoTotalKg: number;
  volumeTotalM3: number;
  itens: ClassificarModalidadeItemResponse[];
}

export interface VeiculoLogistica {
  id?: number;
  empresaId?: number;
  filialId?: number;
  placa: string;
  modelo: string;
  tipoVeiculo: TipoVeiculo | string;
  taraKg: number;
  capacidadePesoKg: number;
  capacidadeVolumeM3: number;
  capacidadePaletes: number;
  status: StatusVeiculo;
  observacoes?: string;
  ativo?: boolean;
  criadoEm?: string;
}

export interface MotoristaLogistica {
  id?: number;
  empresaId?: number;
  filialId?: number;
  usuarioId?: number | null;
  nome: string;
  cpf: string;
  cnh: string;
  categoriaCnh: string;
  validadeCnh: string;
  telefone?: string;
  status: 'ATIVO' | 'AFASTADO' | 'FERIAS' | 'INATIVO';
  ativo?: boolean;
  criadoEm?: string;
}

export interface AjudanteLogistica {
  id?: number;
  empresaId?: number;
  filialId?: number;
  usuarioId?: number | null;
  nome: string;
  documento?: string;
  telefone?: string;
  status: 'ATIVO' | 'AFASTADO' | 'INATIVO';
  ativo?: boolean;
  criadoEm?: string;
}

export interface RegiaoEntrega {
  id?: number;
  empresaId?: number;
  filialId?: number;
  codigo: string;
  nome: string;
  cidade?: string;
  uf?: string;
  cepInicio?: string;
  cepFim?: string;
  valorFreteBase: number;
  prazoPadraoDias: number;
  capacidadePadraoPedidos: number;
  capacidadePadraoPesoKg: number;
  capacidadePadraoVolumeM3: number;
  ativo: boolean;
  criadoEm?: string;
}

export interface RotaBairro {
  id?: number;
  bairro: string;
  cidade: string;
  uf: string;
  cepPrefixo?: string;
  ordemAtendimento?: number;
  ativo?: boolean;
}

export interface RotaEntrega {
  id?: number;
  empresaId?: number;
  filialId?: number;
  regiaoId?: number | null;
  codigo: string;
  nome: string;
  diasSemana?: string;
  turnoPadrao?: string;
  distanciaEstimadaKm?: number | null;
  tempoEstimadoMin?: number | null;
  ativo: boolean;
  bairros: RotaBairro[];
  criadoEm?: string;
}

export interface EnderecoEstoque {
  id?: number;
  empresaId?: number;
  filialId?: number;
  codigo: string;
  deposito: string;
  rua: string;
  predio?: string;
  nivel?: string;
  apartamento?: string;
  tipoArea: string;
  capacidadePesoKg?: number | null;
  capacidadeVolumeM3?: number | null;
  ordemPicking: number;
  ativo: boolean;
  criadoEm?: string;
}

export interface JanelaAtendimento {
  id?: number;
  empresaId?: number;
  filialId?: number;
  codigo: string;
  nome: string;
  horaInicio: string;
  horaFim: string;
  modalidade?: ModalidadeEntrega;
  capacidadePedidos: number;
  capacidadePesoKg: number;
  capacidadeVolumeM3: number;
  ativo: boolean;
  criadoEm?: string;
}

export type TipoBloqueioCalendario = 'FERIADO' | 'MANUTENCAO' | 'INVENTARIO' | 'OUTRO';

export interface BloqueioCalendario {
  id?: number;
  empresaId?: number;
  filialId?: number;
  dataBloqueio: string;
  janelaId?: number | null;
  regiaoId?: number | null;
  motivo: string;
  tipoBloqueio: TipoBloqueioCalendario | string;
  ativo?: boolean;
  criadoEm?: string;
}

export type CategoriaMotivoOcorrencia =
  | 'ENTREGA'
  | 'CLIENTE_AUSENTE'
  | 'ENDERECO_INCORRETO'
  | 'RECUSA'
  | 'AVARIA'
  | 'ATRASO'
  | 'OUTRO';

export interface MotivoOcorrencia {
  id?: number;
  empresaId?: number;
  filialId?: number;
  codigo: string;
  descricao: string;
  categoria: CategoriaMotivoOcorrencia | string;
  exigeFoto: boolean;
  permiteReagendamento: boolean;
  geraEstornoEstoque: boolean;
  ativo: boolean;
  criadoEm?: string;
}

export interface DisponibilidadeQuery {
  dataInicio?: string;
  dataFim?: string;
  regiaoId?: number | null;
  modalidade?: ModalidadeEntrega | '';
}

export interface DisponibilidadeSlotResponse {
  dataEntrega: string;
  janelaId: number;
  janelaCodigo: string;
  janelaNome: string;
  horaInicio: string;
  horaFim: string;
  modalidade: ModalidadeEntrega;
  regiaoId?: number | null;
  capacidadePedidos: number;
  pedidosAlocados: number;
  vagasRestantes: number;
  capacidadePesoKg: number;
  pesoAlocadoKg: number;
  capacidadeVolumeM3: number;
  volumeAlocadoM3: number;
  bloqueado: boolean;
  motivoBloqueio?: string | null;
}

export interface DisponibilidadeDia {
  dataEntrega: string;
  bloqueado: boolean;
  motivoBloqueio?: string | null;
  disponivel: boolean;
  slots: DisponibilidadeSlotResponse[];
}

export function groupDisponibilidadeByDay(slots: readonly DisponibilidadeSlotResponse[]): DisponibilidadeDia[] {
  const byDate = new Map<string, DisponibilidadeSlotResponse[]>();
  for (const slot of slots ?? []) {
    const key = (slot.dataEntrega ?? '').slice(0, 10);
    if (!key) continue;
    const list = byDate.get(key) ?? [];
    list.push(slot);
    byDate.set(key, list);
  }
  return Array.from(byDate.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([dataEntrega, daySlots]) => {
      const bloqueado = daySlots.length > 0 && daySlots.every((s) => s.bloqueado);
      const motivoBloqueio = daySlots.find((s) => s.bloqueado && s.motivoBloqueio)?.motivoBloqueio ?? null;
      const disponivel = !bloqueado && daySlots.some((s) => !s.bloqueado && s.vagasRestantes > 0);
      return {
        dataEntrega,
        bloqueado,
        motivoBloqueio,
        disponivel,
        slots: daySlots
      };
    });
}

export interface PedidoPendenteItemSaldo {
  produtoId: number;
  descricaoProduto: string;
  unidadeMedida?: string;
  quantidadeVendida: number;
  quantidadeAgendada: number;
  saldoPendente: number;
}

export interface PedidoPendenteLogistica {
  vendaId: number;
  numeroVenda?: string;
  clienteId: number;
  clienteNome: string;
  statusVenda: string;
  estoqueMovimentado: boolean;
  dataVenda: string;
  saldoPendenteTotal: number;
  itens: PedidoPendenteItemSaldo[];
  valorTotal?: number | null;
  valorFrete?: number | null;
  enderecoEntregaId?: number | null;
  enderecoResumo?: string | null;
  regiaoId?: number | null;
  observacaoEntrega?: string | null;
}

export interface AgendamentoEntregaItem {
  id?: number;
  produtoId: number;
  descricaoProduto?: string;
  unidadeMedida?: string;
  modalidade?: ModalidadeEntrega;
  quantidadeSolicitada: number;
  quantidadeAtendida?: number;
  pesoTotalKg?: number;
  volumeTotalM3?: number;
}

export interface AgendamentoResumoModalidade {
  id: number;
  codigoAgendamento: string;
  modalidade: ModalidadeEntrega;
  status: StatusAgendamento;
  dataAgendada?: string | null;
  codigoRetirada?: string | null;
  pesoTotalKg?: number;
  volumeTotalM3?: number;
  itens: AgendamentoEntregaItem[];
}

export interface AgendamentoEntrega {
  id: number;
  empresaId?: number;
  filialId?: number;
  vendaId: number;
  clienteId: number;
  enderecoEntregaId?: number | null;
  regiaoId?: number | null;
  rotaId?: number | null;
  janelaId?: number | null;
  capacidadeDiaId?: number | null;
  codigoAgendamento?: string;
  modalidade: ModalidadeEntrega;
  status: StatusAgendamento;
  dataAgendada?: string | null;
  codigoRetirada?: string | null;
  destinatarioNome?: string | null;
  destinatarioTelefone?: string | null;
  enderecoResumo?: string | null;
  pesoTotalKg?: number;
  volumeTotalM3?: number;
  motivoReagendamento?: string | null;
  motivoCancelamento?: string | null;
  criadoEm?: string;
  atualizadoEm?: string;
  canceladoEm?: string | null;
  itens: AgendamentoEntregaItem[];
  desdobramentos?: AgendamentoResumoModalidade[];
  numeroVenda?: string | null;
  janelaNome?: string | null;
  regiaoNome?: string | null;
}

export interface CriarAgendamentoItemRequest {
  produtoId: number;
  quantidade: number;
  modalidade?: ModalidadeEntrega;
}

export interface CriarAgendamentoRequest {
  vendaId: number;
  modalidade?: ModalidadeEntrega;
  dataAgendada?: string | null;
  janelaId?: number | null;
  regiaoId?: number | null;
  rotaId?: number | null;
  enderecoEntregaId?: number | null;
  destinatarioNome?: string;
  destinatarioTelefone?: string;
  enderecoResumo?: string;
  itens: CriarAgendamentoItemRequest[];
  idempotencyKey?: string;
}

export interface ReagendarAgendamentoRequest {
  novaDataAgendada: string;
  novaJanelaId?: number | null;
  novaRegiaoId?: number | null;
  motivo?: string;
}

export interface CancelarAgendamentoRequest {
  motivo?: string;
}

export interface AgendamentoListQuery {
  dataInicio?: string;
  dataFim?: string;
  regiaoId?: number | null;
  vendaId?: number | null;
  clienteId?: number | null;
  status?: StatusAgendamento | '';
  modalidade?: ModalidadeEntrega | '';
  q?: string;
}

export interface CalendarioAgendamentoQuery {
  dataInicio?: string;
  dataFim?: string;
  regiaoId?: number | null;
}

export interface CalendarioAgendamentoDiaResponse {
  data: string;
  bloqueado: boolean;
  motivoBloqueio?: string | null;
  totalAgendamentos: number;
  agendamentos: AgendamentoEntrega[];
}

// --- Lote 2: Separacao (Picking), Conferencia e Retirada no Balcao de Expedicao ---

export type SeparacaoStatus =
  | 'AGUARDANDO_LIBERACAO'
  | 'AGUARDANDO_SEPARACAO'
  | 'EM_SEPARACAO'
  | 'SEPARACAO_PARCIAL'
  | 'AGUARDANDO_CONFERENCIA'
  | 'COM_DIVERGENCIA'
  | 'SEPARACAO_CONCLUIDA'
  | 'AGUARDANDO_ORDEM_ENTREGA'
  | 'CANCELADA';

export type TipoLoteSeparacao = 'INDIVIDUAL' | 'AGRUPADA' | 'POR_LOCALIZACAO';

export type SeparacaoItemStatus =
  | 'PENDENTE'
  | 'EM_SEPARACAO'
  | 'SEPARADO'
  | 'PARCIAL'
  | 'CONFERIDO'
  | 'DIVERGENTE'
  | 'CANCELADO';

export type ConferenciaStatus = 'EM_CONFERENCIA' | 'CONCLUIDA' | 'COM_DIVERGENCIA' | 'CANCELADA';

export type DivergenciaResolucaoStatus = 'PENDENTE' | 'APROVADA' | 'REJEITADA' | 'RESOLVIDA';

export type EncaminhamentoDivergencia =
  | 'NOVA_SEPARACAO'
  | 'OUTRA_LOCALIZACAO'
  | 'TRANSFERENCIA_FILIAL'
  | 'REAGENDAMENTO'
  | 'ENTREGA_PARCIAL'
  | 'ANALISE_GESTOR'
  | 'CANCELAMENTO_AUTORIZADO';

export interface CriarSeparacaoRequest {
  agendamentoIds: number[];
  tipoLote?: TipoLoteSeparacao | null;
  separadorUsuarioId?: number | null;
  prioridade?: number | null;
  aguardarLiberacao?: boolean | null;
  observacoes?: string | null;
  idempotencyKey?: string | null;
}

export interface SepararItemRequest {
  quantidadeSeparada: number;
  codigoBarrasLido?: string | null;
  loteProduto?: string | null;
  validadeProduto?: string | null;
  numeroSerie?: string | null;
  depositoEnderecoId?: number | null;
  motivoDivergencia?: string | null;
  encaminhamento?: EncaminhamentoDivergencia | null;
  observacoes?: string | null;
}

export interface BiparSeparacaoRequest {
  codigoBarras: string;
  quantidadeLida?: number | null;
  depositoEnderecoId?: number | null;
  loteProduto?: string | null;
  validadeProduto?: string | null;
  numeroSerie?: string | null;
  observacoes?: string | null;
}

export interface FinalizarSeparacaoRequest {
  observacoes?: string | null;
}

export interface CancelarSeparacaoRequest {
  motivo: string;
  cancelarAgendamento?: boolean | null;
}

export interface EntregarBalcaoRequest {
  codigoRetirada: string;
  recebedorNome: string;
  recebedorDocumento?: string | null;
  observacoes?: string | null;
  idempotencyKey?: string | null;
}

export interface IniciarConferenciaRequest {
  volumesEsperados?: number | null;
  observacoes?: string | null;
  idempotencyKey?: string | null;
}

export interface RegistrarConferenciaItemRequest {
  separacaoItemId?: number | null;
  codigoBarrasLido?: string | null;
  quantidadeConferida: number;
  motivoDivergencia?: string | null;
  encaminhamento?: EncaminhamentoDivergencia | null;
  danificado?: boolean | null;
}

export interface RegistrarConferenciaRequest {
  volumesConferidos?: number | null;
  observacoes?: string | null;
  itens: RegistrarConferenciaItemRequest[];
}

export interface AprovarDivergenciaRequest {
  encaminhamento?: EncaminhamentoDivergencia | null;
  justificativa: string;
}

export interface SeparacaoRateioResponse {
  id: number;
  agendamentoId: number;
  agendamentoItemId: number;
  codigoAgendamento?: string | null;
  vendaId?: number | null;
  numeroVenda?: string | null;
  clienteNome?: string | null;
  quantidadeRateada?: number | null;
  quantidadeSeparadaRateada?: number | null;
  quantidadeFaltanteRateada?: number | null;
  quantidadeConferidaRateada?: number | null;
}

export interface SeparacaoItemResponse {
  id: number;
  loteId: number;
  agendamentoItemId?: number | null;
  produtoId: number;
  codigoInterno?: string | null;
  codigoBarras?: string | null;
  descricaoProduto: string;
  unidadeMedida?: string | null;
  depositoEnderecoId?: number | null;
  localizacaoCodigo?: string | null;
  ordemPicking: number;
  loteProduto?: string | null;
  validadeProduto?: string | null;
  numeroSerie?: string | null;
  codigoBarrasLido?: string | null;
  quantidadeSolicitada?: number | null;
  quantidadeSeparada?: number | null;
  quantidadeFaltante?: number | null;
  quantidadeConferida?: number | null;
  fragil: boolean;
  cuidadosEspeciais?: string | null;
  motivoDivergencia?: string | null;
  encaminhamento?: EncaminhamentoDivergencia | null;
  separadoPor?: string | null;
  separadoEm?: string | null;
  observacoes?: string | null;
  status: SeparacaoItemStatus;
  rateios: SeparacaoRateioResponse[];
}

export interface DivergenciaSeparacaoResponse {
  id: number;
  loteId: number;
  separacaoItemId?: number | null;
  conferenciaId?: number | null;
  produtoId?: number | null;
  descricaoProduto?: string | null;
  tipoDivergencia: string;
  quantidadeEsperada?: number | null;
  quantidadeEncontrada?: number | null;
  quantidadeDiferenca?: number | null;
  statusResolucao: DivergenciaResolucaoStatus;
  encaminhamento?: EncaminhamentoDivergencia | null;
  motivo?: string | null;
  justificativaResolucao?: string | null;
  codigoBarrasLido?: string | null;
  resolvidoPor?: string | null;
  resolvidoEm?: string | null;
  criadoPor?: string | null;
  criadoEm?: string | null;
}

export interface ConferenciaResponse {
  id: number;
  loteId: number;
  codigoLote: string;
  conferenteUsuarioId?: number | null;
  conferenteNome?: string | null;
  conferenciaCega: boolean;
  status: ConferenciaStatus;
  volumesEsperados?: number | null;
  volumesConferidos?: number | null;
  observacoes?: string | null;
  iniciadoEm?: string | null;
  concluidoEm?: string | null;
  criadoPor?: string | null;
  criadoEm?: string | null;
  itens: SeparacaoItemResponse[];
  divergencias: DivergenciaSeparacaoResponse[];
}

export interface SeparacaoLoteResponse {
  id: number;
  empresaId?: number;
  filialId?: number;
  codigoLote: string;
  tipoLote: TipoLoteSeparacao;
  modalidadeCanal: ModalidadeEntrega | string;
  agendamentoId?: number | null;
  separadorUsuarioId?: number | null;
  separadorNome?: string | null;
  status: SeparacaoStatus;
  prioridade: number;
  slaLimiteEm?: string | null;
  iniciadoEm?: string | null;
  concluidoEm?: string | null;
  observacoes?: string | null;
  retiradaEntregueEm?: string | null;
  retiradaRecebedorNome?: string | null;
  retiradaRecebedorDoc?: string | null;
  retiradaObservacoes?: string | null;
  canceladoEm?: string | null;
  motivoCancelamento?: string | null;
  criadoPor?: string | null;
  criadoEm?: string | null;
  atualizadoEm?: string | null;
  totalItens: number;
  totalDivergenciasAbertas: number;
  codigoRetirada?: string | null;
  itens: SeparacaoItemResponse[];
  conferenciaAtual?: ConferenciaResponse | null;
  divergencias: DivergenciaSeparacaoResponse[];
}

export interface SeparacaoFilaResumoResponse {
  status: SeparacaoStatus;
  total: number;
  expressasRetirada: number;
  entregasDomicilio: number;
}

export interface SeparacaoListQuery {
  status?: SeparacaoStatus | '';
  modalidadeCanal?: ModalidadeEntrega | '';
  tipoLote?: TipoLoteSeparacao | '';
  separadorId?: number | null;
  prioridade?: number | null;
  vendaId?: number | null;
  numeroPedido?: string;
  clienteId?: number | null;
  clienteNome?: string;
  produtoId?: number | null;
  codigoBarras?: string;
  dataVendaInicio?: string;
  dataVendaFim?: string;
  dataEntregaInicio?: string;
  dataEntregaFim?: string;
  localizacao?: string;
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

// --- Lote 3: Ordens de Entrega, Planejamento de Cargas & Romaneios e Carregamento & Expedicao ---

export type OrdemEntregaStatus =
  | 'PENDENTE'
  | 'AGENDADA'
  | 'EM_SEPARACAO'
  | 'SEPARADA'
  | 'AGUARDANDO_CARREGAMENTO'
  | 'CARREGADA'
  | 'EM_TRANSPORTE'
  | 'CHEGADA_DESTINO'
  | 'PARCIALMENTE_ENTREGUE'
  | 'ENTREGUE'
  | 'NAO_REALIZADA'
  | 'EM_RETORNO'
  | 'REAGENDADA'
  | 'CANCELADA';

export type TipoDocumentoOrdem =
  | 'VENDA'
  | 'NFE'
  | 'NFCE'
  | 'DANFE'
  | 'ROMANEIO'
  | 'POD'
  | 'COMPLEMENTAR';

export interface CriarOrdemItemRequest {
  vendaId?: number | null;
  agendamentoItemId?: number | null;
  produtoId: number;
  quantidadeProgramada: number;
  loteProduto?: string | null;
  numeroSerie?: string | null;
  validadeProduto?: string | null;
}

export interface CriarVolumeRequest {
  pesoKg?: number | null;
  volumeM3?: number | null;
  descricao?: string | null;
}

export interface CriarOrdemEntregaRequest {
  vendaId?: number | null;
  vendaIds?: number[] | null;
  agendamentoId?: number | null;
  agendamentoIds?: number[] | null;
  separacaoLoteId?: number | null;
  enderecoEntregaId?: number | null;
  regiaoId?: number | null;
  rotaId?: number | null;
  janelaId?: number | null;
  dataProgramada?: string | null;
  destinatarioNome?: string | null;
  destinatarioTelefone?: string | null;
  enderecoEntregaResumo?: string | null;
  enderecoReferencia?: string | null;
  enderecoInstrucoesAcesso?: string | null;
  transporteResumo?: string | null;
  quantidadeVolumes?: number | null;
  observacaoMotorista?: string | null;
  instrucoesManuseio?: string | null;
  observacoesInternas?: string | null;
  itens?: CriarOrdemItemRequest[] | null;
  volumes?: CriarVolumeRequest[] | null;
  idempotencyKey?: string | null;
}

export interface GerarVolumesRequest {
  quantidadeVolumes: number;
  descricaoPadrao?: string | null;
}

export interface VincularDocumentoRequest {
  tipoDocumento: TipoDocumentoOrdem;
  referenciaId?: number | null;
  numeroDocumento: string;
  chaveAcesso?: string | null;
  observacao?: string | null;
}

export interface ReagendarDestinoOrdemRequest {
  novaDataProgramada?: string | null;
  novaJanelaId?: number | null;
  novoEnderecoEntregaId?: number | null;
  novoEnderecoResumo?: string | null;
  novaReferencia?: string | null;
  novasInstrucoesAcesso?: string | null;
  novoDestinatarioNome?: string | null;
  novoDestinatarioTelefone?: string | null;
  observacaoMotorista?: string | null;
  motivo: string;
}

export interface CancelarOrdemEntregaRequest {
  motivo: string;
}

export interface OrdemEntregaItemResponse {
  id: number;
  vendaId?: number | null;
  numeroVenda?: string | null;
  agendamentoId?: number | null;
  agendamentoItemId?: number | null;
  produtoId: number;
  descricaoProduto: string;
  codigoBarras?: string | null;
  unidadeMedida?: string | null;
  quantidadeProgramada: number;
  quantidadeCarregada: number;
  quantidadeEntregue: number;
  quantidadeRetornada: number;
  pesoBrutoKg?: number | null;
  volumeM3?: number | null;
  loteProduto?: string | null;
  numeroSerie?: string | null;
  validadeProduto?: string | null;
  fragil: boolean;
}

export interface OrdemVolumeResponse {
  id: number;
  codigoVolume: string;
  etiquetaCodigo: string;
  numeroSequencia: number;
  totalVolumes: number;
  pesoKg?: number | null;
  volumeM3?: number | null;
  descricao?: string | null;
  carregado: boolean;
  carregadoEm?: string | null;
}

export interface OrdemDocumentoResponse {
  id: number;
  tipoDocumento: TipoDocumentoOrdem;
  referenciaId?: number | null;
  numeroDocumento: string;
  chaveAcesso?: string | null;
  observacao?: string | null;
  criadoEm?: string | null;
}

export interface ImpactoAlteracaoOrdemResponse {
  emCargaAtiva: boolean;
  cargaId?: number | null;
  numeroRomaneio?: string | null;
  emTransito: boolean;
  requerReplanejamentoCarga: boolean;
  mensagemImpacto?: string | null;
}

export interface OrdemEntregaResponse {
  id: number;
  empresaId?: number;
  filialId?: number;
  numeroOrdem: string;
  qrToken: string;
  vendaId?: number | null;
  vendaIds: number[];
  agendamentoId?: number | null;
  separacaoLoteId?: number | null;
  clienteId?: number | null;
  clienteNome?: string | null;
  clienteDocumento?: string | null;
  enderecoEntregaId?: number | null;
  regiaoId?: number | null;
  rotaId?: number | null;
  janelaId?: number | null;
  janelaNome?: string | null;
  status: OrdemEntregaStatus;
  destinatarioNome?: string | null;
  destinatarioTelefone?: string | null;
  enderecoEntregaResumo?: string | null;
  enderecoReferencia?: string | null;
  enderecoInstrucoesAcesso?: string | null;
  transporteResumo?: string | null;
  pesoTotalKg: number;
  volumeTotalM3: number;
  quantidadeVolumes: number;
  valorFrete?: number | null;
  dataProgramada?: string | null;
  observacaoMotorista?: string | null;
  instrucoesManuseio?: string | null;
  observacoesInternas?: string | null;
  reimpressoesCount: number;
  emitidaEm?: string | null;
  emitidaPorUsuarioId?: number | null;
  emitidaPor?: string | null;
  version?: number | null;
  itens: OrdemEntregaItemResponse[];
  volumes: OrdemVolumeResponse[];
  documentos: OrdemDocumentoResponse[];
  impactoAlteracao?: ImpactoAlteracaoOrdemResponse | null;
}

export interface OrdemEntregaListQuery {
  status?: OrdemEntregaStatus | '';
  clienteId?: number | null;
  vendaId?: number | null;
  agendamentoId?: number | null;
  dataInicio?: string;
  dataFim?: string;
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export type CargaStatus =
  | 'PLANEJADA'
  | 'EM_CARREGAMENTO'
  | 'CARREGADA'
  | 'EM_TRANSITO'
  | 'EM_CONFERENCIA_RETORNO'
  | 'ENCERRADA'
  | 'CANCELADA';

export type ParadaStatus =
  | 'PENDENTE'
  | 'EM_CARREGAMENTO'
  | 'CARREGADA'
  | 'EM_TRANSITO'
  | 'CHEGADA'
  | 'ENTREGUE'
  | 'PARCIAL'
  | 'NAO_REALIZADA'
  | 'CANCELADA';

export interface CriarCargaRequest {
  dataProgramada: string;
  horarioPrevistoSaida?: string | null;
  veiculoId?: number | null;
  motoristaId?: number | null;
  rotaId?: number | null;
  regiaoId?: number | null;
  ajudanteIds?: number[] | null;
  ordemEntregaIds?: number[] | null;
  capacidadeVolumesMax?: number | null;
  autorizarSobrecarga?: boolean | null;
  sobrecargaJustificativa?: string | null;
  observacoes?: string | null;
  idempotencyKey?: string | null;
}

export interface AtualizarCargaRequest {
  dataProgramada?: string | null;
  horarioPrevistoSaida?: string | null;
  veiculoId?: number | null;
  motoristaId?: number | null;
  rotaId?: number | null;
  regiaoId?: number | null;
  ajudanteIds?: number[] | null;
  capacidadeVolumesMax?: number | null;
  autorizarSobrecarga?: boolean | null;
  sobrecargaJustificativa?: string | null;
  observacoes?: string | null;
}

export interface AdicionarOrdensCargaRequest {
  ordemEntregaIds: number[];
  autorizarSobrecarga?: boolean | null;
  sobrecargaJustificativa?: string | null;
}

export interface ParadaOrdemInput {
  ordemEntregaId: number;
  horarioPrevisto?: string | null;
  prioridade?: number | null;
}

export interface ReordenarParadasRequest {
  paradas: ParadaOrdemInput[];
}

export interface CancelarCargaRequest {
  motivo: string;
}

export interface RegistrarCarregamentoRequest {
  ordemEntregaId?: number | null;
  volumeId?: number | null;
  produtoId?: number | null;
  codigoBarrasLido?: string | null;
  quantidadeCarregada?: number | null;
  carregarOrdemCompleta?: boolean | null;
  divergencia?: string | null;
  observacao?: string | null;
  idempotencyKey?: string | null;
}

export interface FinalizarCarregamentoRequest {
  confirmarPendentes?: boolean | null;
  observacao?: string | null;
}

export interface AutorizarSaidaRequest {
  observacao?: string | null;
  idempotencyKey?: string | null;
}

export interface CargaAjudanteResponse {
  id: number;
  ajudanteId: number;
  nome: string;
  telefone?: string | null;
}

export interface CargaParadaResponse {
  id: number;
  ordemEntregaId: number;
  numeroOrdem: string;
  statusOrdem: OrdemEntregaStatus;
  sequenciaEntregaFifo: number;
  ordemCarregamentoLifo: number;
  clienteId?: number | null;
  clienteNome?: string | null;
  enderecoResumo?: string | null;
  horarioPrevisto?: string | null;
  prioridade: number;
  statusParada: ParadaStatus;
  carregada: boolean;
  pesoTotalKg: number;
  volumeTotalM3: number;
  quantidadeVolumes: number;
  vendaIds: number[];
  chegadaEm?: string | null;
  concluidaEm?: string | null;
}

export interface CarregamentoRegistroResponse {
  id: number;
  ordemEntregaId?: number | null;
  volumeId?: number | null;
  produtoId?: number | null;
  codigoBarrasLido?: string | null;
  quantidadeCarregada?: number | null;
  divergencia?: string | null;
  observacao?: string | null;
  operadorUsuarioId?: number | null;
  iniciadoEm?: string | null;
  concluidoEm?: string | null;
  idempotencyKey?: string | null;
}

export interface CapacidadeResumoResponse {
  pesoTotalKg: number;
  capacidadePesoUtilKg?: number | null;
  ocupacaoPesoPct?: number | null;
  volumeTotalM3: number;
  capacidadeVolumeM3?: number | null;
  ocupacaoVolumePct?: number | null;
  volumesTotais: number;
  capacidadeVolumesMax?: number | null;
  sobrecargaDetectada: boolean;
  sobrecargaAutorizada: boolean;
  sobrecargaJustificativa?: string | null;
  sobrecargaAutorizadaPorUsuarioId?: number | null;
}

export interface CargaResponse {
  id: number;
  empresaId?: number;
  filialId?: number;
  numeroRomaneio: string;
  codigoManifesto: string;
  status: CargaStatus;
  veiculoId?: number | null;
  veiculoPlaca?: string | null;
  veiculoModelo?: string | null;
  motoristaId?: number | null;
  motoristaNome?: string | null;
  motoristaCnh?: string | null;
  rotaId?: number | null;
  rotaNome?: string | null;
  regiaoId?: number | null;
  regiaoNome?: string | null;
  dataProgramada: string;
  horarioPrevistoSaida?: string | null;
  capacidade: CapacidadeResumoResponse;
  reimpressoesCount: number;
  saidaEm?: string | null;
  saidaAutorizadaPorUsuarioId?: number | null;
  encerradaEm?: string | null;
  observacoes?: string | null;
  criadoPor?: string | null;
  criadoEm?: string | null;
  version?: number | null;
  ajudantes: CargaAjudanteResponse[];
  paradas: CargaParadaResponse[];
  registrosCarregamento: CarregamentoRegistroResponse[];
}

export interface ChecklistItemResponse {
  codigo: number;
  chave: string;
  descricao: string;
  aprovado: boolean;
  detalhe?: string | null;
}

export interface ChecklistSaidaResponse {
  cargaId: number;
  numeroRomaneio: string;
  statusCarga: CargaStatus;
  aptoParaSaida: boolean;
  itens: ChecklistItemResponse[];
}

export interface RomaneioClienteItemResponse {
  produtoId: number;
  descricaoProduto: string;
  unidadeMedida?: string | null;
  quantidadeTotal: number;
  vendaIds: number[];
  numerosVenda: string[];
  fragil: boolean;
}

export interface RomaneioClienteGrupoResponse {
  clienteId?: number | null;
  clienteNome?: string | null;
  enderecoResumo?: string | null;
  primeiraSequenciaFifo: number;
  ordemEntregaIds: number[];
  numerosOrdem: string[];
  vendaIds: number[];
  numerosVenda: string[];
  documentosFiscais: string[];
  pesoTotalKg: number;
  volumeTotalM3: number;
  volumesTotais: number;
  itensConsolidados: RomaneioClienteItemResponse[];
}

export interface RomaneioConsolidadoClientesResponse {
  cargaId: number;
  numeroRomaneio: string;
  codigoManifesto: string;
  dataProgramada: string;
  veiculoPlaca?: string | null;
  motoristaNome?: string | null;
  totalClientes: number;
  totalOrdens: number;
  totalPedidos: number;
  pesoTotalKg: number;
  volumeTotalM3: number;
  volumesTotais: number;
  clientes: RomaneioClienteGrupoResponse[];
}

export interface CargaListQuery {
  status?: CargaStatus | '';
  veiculoId?: number | null;
  motoristaId?: number | null;
  rotaId?: number | null;
  dataInicio?: string;
  dataFim?: string;
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

// --- Lote 4: Transporte, Acompanhamento Cronologico, Evidencias LGPD, POD, Qualidade e Notificacoes Outbox ---

export type EtapaHistoricoLogistico =
  | 'PEDIDO_APROVADO'
  | 'ENTREGA_AGENDADA'
  | 'AGUARDANDO_SEPARACAO'
  | 'EM_SEPARACAO'
  | 'SEPARACAO_CONCLUIDA'
  | 'CONFERENCIA_CONCLUIDA'
  | 'ORDEM_EMITIDA'
  | 'AGUARDANDO_CARREGAMENTO'
  | 'CARREGAMENTO_CONCLUIDO'
  | 'EM_TRANSPORTE'
  | 'CHEGADA_DESTINO'
  | 'ENTREGA_PARCIAL'
  | 'ENTREGA_CONCLUIDA'
  | 'ENTREGA_NAO_REALIZADA'
  | 'EM_RETORNO'
  | 'REAGENDADA'
  | 'CANCELADA';

export type OrigemEventoLogistico = 'WEB' | 'MOBILE_MOTORISTA' | 'SISTEMA';

export type TipoEvidenciaArquivo =
  | 'ASSINATURA_POD'
  | 'FOTO_POD'
  | 'FOTO_OCORRENCIA'
  | 'DOCUMENTO_RETORNO';

export type TipoEntregaPod = 'INTEGRAL' | 'PARCIAL';

export type NotificacaoLogisticaEventoTipo =
  | 'ENTREGA_AGENDADA'
  | 'AGENDAMENTO_ALTERADO'
  | 'ENTREGA_CONFIRMADA'
  | 'ENTREGA_EM_TRANSPORTE'
  | 'ENTREGA_CONCLUIDA'
  | 'ENTREGA_NAO_REALIZADA'
  | 'REAGENDAMENTO';

export type NotificacaoLogisticaCanal = 'IN_APP' | 'EMAIL' | 'WHATSAPP';

export type NotificacaoOutboxStatus =
  | 'PENDENTE'
  | 'ENVIADA'
  | 'FALHA'
  | 'DEAD_LETTER'
  | 'IGNORADA_SEM_INTEGRACAO';

export interface HistoricoEventoResponse {
  id: number;
  ordemEntregaId?: number | null;
  cargaId?: number | null;
  agendamentoId?: number | null;
  vendaId?: number | null;
  etapa: EtapaHistoricoLogistico;
  statusAnterior?: string | null;
  statusNovo?: string | null;
  descricao?: string | null;
  atorUsuarioId?: number | null;
  atorNome?: string | null;
  origem: OrigemEventoLogistico;
  latitude?: number | null;
  longitude?: number | null;
  precisaoM?: number | null;
  capturedAtClient?: string | null;
  clientEventId?: string | null;
  ocorridoEm: string;
}

export interface ComprovanteItemResponse {
  id: number;
  ordemEntregaItemId: number;
  produtoId?: number | null;
  descricaoProduto: string;
  quantidadeProgramada: number;
  quantidadeEntregue: number;
  quantidadeNaoEntregue: number;
  motivoNaoEntrega?: string | null;
}

export interface QuestionarioQualidadeResponse {
  id: number;
  ordemEntregaId: number;
  comprovanteId?: number | null;
  notaGeral: number;
  pontualidadeOk: boolean;
  integridadeOk: boolean;
  atendimentoOk: boolean;
  comentario?: string | null;
  respondidoPor?: string | null;
  respondidoEm: string;
}

export interface ComprovanteEntregaResponse {
  id: number;
  ordemEntregaId: number;
  cargaId?: number | null;
  tipoEntrega: TipoEntregaPod;
  recebedorNome: string;
  recebedorDocumento?: string | null;
  entregueEm: string;
  observacoes?: string | null;
  assinaturaEvidenciaId?: number | null;
  fotoEvidenciaId?: number | null;
  latitude?: number | null;
  longitude?: number | null;
  precisaoM?: number | null;
  capturedAtClient?: string | null;
  clientEventId?: string | null;
  registradoPorUsuarioId?: number | null;
  anonimizadoEm?: string | null;
  statusOrdemAtual: OrdemEntregaStatus;
  statusCargaAtual?: CargaStatus | null;
  requerConferenciaRetorno: boolean;
  itens: ComprovanteItemResponse[];
  questionario?: QuestionarioQualidadeResponse | null;
}

export interface TimelineOrdemResponse {
  ordemEntregaId: number;
  numeroOrdem: string;
  statusAtual: OrdemEntregaStatus;
  clienteNome?: string | null;
  destinatarioNome?: string | null;
  destinatarioTelefone?: string | null;
  enderecoEntregaResumo?: string | null;
  dataProgramada?: string | null;
  cargaId?: number | null;
  numeroRomaneio?: string | null;
  eventos: HistoricoEventoResponse[];
  comprovantes: ComprovanteEntregaResponse[];
  questionarios: QuestionarioQualidadeResponse[];
}

export interface MotoristaItemResumo {
  ordemEntregaItemId: number;
  produtoId: number;
  descricaoProduto: string;
  codigoBarras?: string | null;
  unidadeMedida?: string | null;
  quantidadeProgramada: number;
  quantidadeCarregada: number;
  quantidadeEntregue: number;
  quantidadeRetornada: number;
  saldoPendente: number;
  fragil: boolean;
}

export interface MotoristaParadaResponse {
  paradaId: number;
  ordemEntregaId: number;
  numeroOrdem: string;
  sequenciaEntregaFifo: number;
  ordemCarregamentoLifo: number;
  statusParada: ParadaStatus;
  statusOrdem: OrdemEntregaStatus;
  clienteId?: number | null;
  clienteNome?: string | null;
  destinatarioNome?: string | null;
  destinatarioTelefone?: string | null;
  enderecoResumo?: string | null;
  enderecoReferencia?: string | null;
  instrucoesAcesso?: string | null;
  observacaoMotorista?: string | null;
  horarioPrevisto?: string | null;
  chegadaEm?: string | null;
  concluidaEm?: string | null;
  quantidadeVolumes: number;
  pesoTotalKg: number;
  itens: MotoristaItemResumo[];
  possuiPod: boolean;
  ultimoTipoEntrega?: TipoEntregaPod | null;
}

export interface MotoristaCargaResponse {
  cargaId: number;
  numeroRomaneio: string;
  codigoManifesto: string;
  status: CargaStatus;
  dataProgramada?: string | null;
  horarioPrevistoSaida?: string | null;
  saidaEm?: string | null;
  veiculoId?: number | null;
  veiculoPlaca?: string | null;
  veiculoModelo?: string | null;
  motoristaId?: number | null;
  motoristaNome?: string | null;
  totalParadas: number;
  paradasConcluidas: number;
  paradasPendentes: number;
  requerConferenciaRetorno: boolean;
  paradas: MotoristaParadaResponse[];
}

export interface RegistrarChegadaRequest {
  observacao?: string | null;
  origem?: OrigemEventoLogistico | null;
  latitude?: number | null;
  longitude?: number | null;
  precisaoM?: number | null;
  capturedAtClient?: string | null;
  clientEventId?: string | null;
  idempotencyKey?: string | null;
}

export interface ChegadaResponse {
  ordemEntregaId: number;
  numeroOrdem: string;
  cargaId?: number | null;
  statusOrdem: OrdemEntregaStatus;
  statusParada: ParadaStatus;
  chegadaEm: string;
  eventoId: number;
  replayIdempotente: boolean;
}

export interface UploadEvidenciaMultipartParams {
  tipoEvidencia: TipoEvidenciaArquivo;
  referenciaTipo?: string | null;
  referenciaId?: number | null;
  retencaoDias?: number | null;
}

export interface UploadEvidenciaBase64Request {
  tipoEvidencia: TipoEvidenciaArquivo;
  referenciaTipo?: string | null;
  referenciaId?: number | null;
  nomeOriginal?: string | null;
  mimeType?: string | null;
  conteudoBase64: string;
  retencaoDias?: number | null;
}

export interface EvidenciaArquivoResponse {
  id: number;
  tipoEvidencia: TipoEvidenciaArquivo;
  referenciaTipo?: string | null;
  referenciaId?: number | null;
  nomeOriginal: string;
  mimeType: string;
  tamanhoBytes: number;
  sha256: string;
  retencaoAte?: string | null;
  anonimizadoEm?: string | null;
  expurgadoEm?: string | null;
  criadoPorUsuarioId?: number | null;
  criadoEm: string;
  conteudoUrl: string;
}

export interface PodItemRequest {
  ordemEntregaItemId: number;
  quantidadeEntregue: number;
  quantidadeNaoEntregue?: number | null;
  motivoNaoEntrega?: string | null;
}

export interface QuestionarioQualidadeInput {
  notaGeral: number;
  pontualidadeOk?: boolean | null;
  integridadeOk?: boolean | null;
  atendimentoOk?: boolean | null;
  comentario?: string | null;
  respondidoPor?: string | null;
}

export interface RegistrarPodRequest {
  recebedorNome: string;
  recebedorDocumento?: string | null;
  entregueEm?: string | null;
  observacoes?: string | null;
  assinaturaEvidenciaId?: number | null;
  fotoEvidenciaId?: number | null;
  latitude?: number | null;
  longitude?: number | null;
  precisaoM?: number | null;
  capturedAtClient?: string | null;
  clientEventId?: string | null;
  origem?: OrigemEventoLogistico | null;
  itens?: PodItemRequest[] | null;
  questionario?: QuestionarioQualidadeInput | null;
  idempotencyKey?: string | null;
}

export interface RegistrarQuestionarioRequest {
  comprovanteId?: number | null;
  notaGeral: number;
  pontualidadeOk?: boolean | null;
  integridadeOk?: boolean | null;
  atendimentoOk?: boolean | null;
  comentario?: string | null;
  respondidoPor?: string | null;
}

export interface EncerrarCargaRequest {
  observacao?: string | null;
}

export interface EncerrarCargaResponse {
  cargaId: number;
  numeroRomaneio: string;
  status: CargaStatus;
  encerradaEm: string;
  totalParadas: number;
  paradasEntregues: number;
  observacao?: string | null;
}

export interface NotificacaoOutboxResponse {
  id: number;
  eventoTipo: NotificacaoLogisticaEventoTipo;
  canal: NotificacaoLogisticaCanal;
  referenciaTipo: string;
  referenciaId: number;
  destinatario?: string | null;
  assunto?: string | null;
  payloadJson?: string | null;
  status: NotificacaoOutboxStatus;
  tentativas: number;
  proximaTentativaEm?: string | null;
  ultimoErro?: string | null;
  enviadaEm?: string | null;
  criadoEm: string;
}

export interface NotificacaoOutboxListQuery {
  eventoTipo?: NotificacaoLogisticaEventoTipo | '';
  canal?: NotificacaoLogisticaCanal | '';
  status?: NotificacaoOutboxStatus | '';
  referenciaTipo?: string;
  referenciaId?: number | null;
  page?: number;
  size?: number;
  sort?: string;
}

// --- Lote 5: Ocorrencias, Retornos/Triagem Fisica, Dashboard (15 Contadores), Indicadores OTIF e 20 Relatorios ---

export type StatusOcorrenciaLogistica = 'ABERTA' | 'EM_TRATAMENTO' | 'RESOLVIDA' | 'CANCELADA';

export type EncaminhamentoOcorrencia =
  | 'REAGENDAR'
  | 'RETORNAR_FILIAL'
  | 'NOVA_SEPARACAO'
  | 'ANALISE_GESTOR'
  | 'CANCELAR_ORDEM'
  | 'ABRIR_DEVOLUCAO'
  | 'RESOLVIDA_NO_LOCAL';

export type TipoOcorrenciaLogistica =
  | 'CLIENTE_AUSENTE'
  | 'ENDERECO_INCORRETO'
  | 'RECUSA_TOTAL'
  | 'RECUSA_PARCIAL'
  | 'AVARIA_TRANSPORTE'
  | 'PRODUTO_DIVERGENTE'
  | 'PROBLEMA_VEICULO'
  | 'REAGENDAMENTO_SOLICITADO'
  | 'ENTREGA_PARCIAL'
  | 'ATRASO_ROTA'
  | 'OUTROS';

export type StatusRetornoMercadoria =
  | 'AGUARDANDO_CONFERENCIA'
  | 'EM_CONFERENCIA'
  | 'CONCLUIDO'
  | 'CANCELADO';

export type CondicaoFisicaRetorno =
  | 'INTEGRO_COMERCIALIZAVEL'
  | 'AVARIADO'
  | 'INCOMPLETO'
  | 'QUARENTENA'
  | 'AGUARDANDO_AVALIACAO';

export type AcaoDestinoRetorno =
  | 'REAGENDAR'
  | 'DEVOLVER_ESTOQUE'
  | 'REGISTRAR_AVARIA'
  | 'REGISTRAR_PERDA'
  | 'QUARENTENA'
  | 'AGUARDANDO_AVALIACAO';

export interface OcorrenciaItemInput {
  ordemEntregaItemId?: number | null;
  produtoId: number;
  quantidade: number;
  observacao?: string | null;
}

export interface CriarOcorrenciaRequest {
  ordemEntregaId?: number | null;
  cargaId?: number | null;
  vendaId?: number | null;
  motivoId?: number | null;
  tipoCodigo?: string | null;
  descricao: string;
  encaminhamento: EncaminhamentoOcorrencia;
  evidenciaId?: number | null;
  ocorridoEm?: string | null;
  novaDataReagendamento?: string | null;
  novaJanelaId?: number | null;
  itens?: OcorrenciaItemInput[] | null;
  idempotencyKey?: string | null;
}

export interface TratarOcorrenciaRequest {
  novoStatus: StatusOcorrenciaLogistica;
  encaminhamento?: EncaminhamentoOcorrencia | null;
  resolucaoObservacao: string;
  novaDataReagendamento?: string | null;
  novaJanelaId?: number | null;
  abrirRetornoAutomatico?: boolean | null;
}

export interface OcorrenciaResponse {
  id: number;
  empresaId?: number;
  filialId?: number;
  ordemEntregaId?: number | null;
  numeroOrdem?: string | null;
  cargaId?: number | null;
  numeroRomaneio?: string | null;
  vendaId?: number | null;
  motivoId?: number | null;
  motivoCodigo?: string | null;
  motivoDescricao?: string | null;
  tipoCodigo: string;
  descricao: string;
  encaminhamento: EncaminhamentoOcorrencia;
  status: StatusOcorrenciaLogistica;
  evidenciaId?: number | null;
  responsavelUsuarioId?: number | null;
  ocorridoEm: string;
  resolvidoEm?: string | null;
  resolucaoObservacao?: string | null;
  itens: OcorrenciaItemInput[];
  retornoGeradoId?: number | null;
  version?: number | null;
  criadoEm: string;
}

export interface OcorrenciaListQuery {
  status?: StatusOcorrenciaLogistica | '';
  tipoCodigo?: string;
  encaminhamento?: EncaminhamentoOcorrencia | '';
  ordemEntregaId?: number | null;
  cargaId?: number | null;
  dataInicio?: string;
  dataFim?: string;
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface RetornoItemInput {
  ordemEntregaItemId?: number | null;
  produtoId: number;
  quantidadeRetornada: number;
  observacao?: string | null;
}

export interface AbrirRetornoRequest {
  cargaId: number;
  ordemEntregaId?: number | null;
  ocorrenciaId?: number | null;
  observacoes?: string | null;
  itens?: RetornoItemInput[] | null;
  idempotencyKey?: string | null;
}

export interface ConferirRetornoItemInput {
  retornoItemId: number;
  condicaoFisica: CondicaoFisicaRetorno;
  acaoDestino: AcaoDestinoRetorno;
  observacao?: string | null;
}

export interface ConferirRetornoRequest {
  itens: ConferirRetornoItemInput[];
  novaDataReagendamento?: string | null;
  observacoes?: string | null;
  encerrarCargaSeConcluido?: boolean | null;
  idempotencyKey?: string | null;
}

export interface RetornoItemResponse {
  id: number;
  ordemEntregaItemId?: number | null;
  produtoId: number;
  descricaoProduto: string;
  quantidadeRetornada: number;
  condicaoFisica: CondicaoFisicaRetorno;
  acaoDestino: AcaoDestinoRetorno;
  estoqueMovimentacaoId?: number | null;
  devolucaoAutorizadaPorUsuarioId?: number | null;
  pendenciaFinanceiraIndicada: boolean;
  observacao?: string | null;
}

export interface RetornoMercadoriaResponse {
  id?: number | null;
  empresaId?: number;
  filialId?: number;
  cargaId: number;
  numeroRomaneio?: string | null;
  statusCarga?: CargaStatus | null;
  ordemEntregaId?: number | null;
  numeroOrdem?: string | null;
  ocorrenciaId?: number | null;
  status: StatusRetornoMercadoria;
  conferenteUsuarioId?: number | null;
  conferidoEm?: string | null;
  observacoes?: string | null;
  cargaEncerrada: boolean;
  pendenciaFinanceiraIndicada: boolean;
  itens: RetornoItemResponse[];
  version?: number | null;
  criadoEm?: string | null;
}

export interface RetornoListQuery {
  status?: StatusRetornoMercadoria | '';
  cargaId?: number | null;
  ordemEntregaId?: number | null;
  dataInicio?: string;
  dataFim?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface ContadoresDashboardDto {
  hoje: number;
  proximosDias: number;
  atrasadas: number;
  aguardandoSeparacao: number;
  emSeparacao: number;
  aguardandoConferencia: number;
  aguardandoCarregamento: number;
  prontasExpedicao: number;
  emTransito: number;
  concluidas: number;
  parciais: number;
  comOcorrencia: number;
  canceladas: number;
  pedidosSemAgendamento: number;
  prioritarias: number;
}

export interface SeriePontoDto {
  chave: string;
  label: string;
  valor: number;
}

export interface SeriesDashboardDto {
  porDia: SeriePontoDto[];
  porPeriodo: SeriePontoDto[];
  porFilial: SeriePontoDto[];
  porMotorista: SeriePontoDto[];
  porVeiculo: SeriePontoDto[];
  porRegiao: SeriePontoDto[];
}

export interface PercentuaisDashboardDto {
  concluidas: number;
  atrasadas: number;
  integrais: number;
  parciais: number;
}

export interface TemposMediosDashboardDto {
  vendaEntregaMin: number;
  separacaoMin: number;
  carregamentoMin: number;
}

export interface DashboardLogisticaResponse {
  dataInicio: string;
  dataFim: string;
  contadores: ContadoresDashboardDto;
  series: SeriesDashboardDto;
  percentuais: PercentuaisDashboardDto;
  temposMedios: TemposMediosDashboardDto;
}

export interface DashboardLogisticaQuery {
  dataInicio?: string;
  dataFim?: string;
}

export interface ProdutividadeFuncionarioDto {
  usuarioId?: number | null;
  nome: string;
  lotesConcluidos: number;
  linhasSeparadas: number;
  unidadesSeparadas: number;
  horasTrabalhadas: number;
  linhasPorHora: number;
  unidadesPorHora: number;
  acuracidadePercent: number;
}

export interface IndicadoresLogisticaResponse {
  dataInicio: string;
  dataFim: string;
  otifPercent: number;
  onTimePercent: number;
  inFullPercent: number;
  orderFillRatePercent: number;
  lineFillRatePercent: number;
  unitFillRatePercent: number;
  leadTimeMediaHoras: number;
  leadTimeP50Horas: number;
  leadTimeP90Horas: number;
  tempoFilaLiberacaoMin: number;
  tempoPickingPackingMin: number;
  tempoDocaEsperaMin: number;
  tempoTransitoMin: number;
  taxaParciaisPercent: number;
  taxaInsucessoPercent: number;
  ocupacaoPesoMediaPercent: number;
  ocupacaoVolumeMediaPercent: number;
  ocupacaoEfetivaMediaPercent: number;
  custoLogisticoMedioPorEntrega: number;
  produtividadePorFuncionario: ProdutividadeFuncionarioDto[];
  totalEntregasConsideradas: number;
  totalCanceladasExcluidasDenominador: number;
}

export type TipoRelatorioLogistico =
  | 'ENTREGAS_PERIODO'
  | 'ENTREGAS_ATRASADAS'
  | 'ENTREGAS_PARCIAIS'
  | 'ENTREGAS_CANCELADAS'
  | 'ENTREGAS_POR_MOTORISTA'
  | 'ENTREGAS_POR_VEICULO'
  | 'ENTREGAS_POR_REGIAO'
  | 'ENTREGAS_POR_CLIENTE'
  | 'PEDIDOS_SEM_AGENDAMENTO'
  | 'AGENDAMENTOS_CAPACIDADE'
  | 'SEPARACAO_PRODUTIVIDADE'
  | 'DIVERGENCIAS_SEPARACAO'
  | 'CARGAS_ROMANEIOS'
  | 'OCORRENCIAS_POR_MOTIVO'
  | 'RETORNOS_DEVOLUCOES'
  | 'AVARIAS_PERDAS_TRANSPORTE'
  | 'COMPROVANTES_POD'
  | 'CUSTO_FRETE_LOGISTICO'
  | 'SLA_OTIF_PERIODO'
  | 'CUSTODIA_ESTOQUE_LOGISTICO';

export type FormatoExportacaoRelatorio = 'CSV' | 'PDF';

export interface CatalogoRelatorioItemDto {
  tipo: TipoRelatorioLogistico;
  titulo: string;
  descricao: string;
}

export interface FiltroRelatorioLogistico {
  dataInicio?: string;
  dataFim?: string;
  clienteId?: number | null;
  motoristaId?: number | null;
  veiculoId?: number | null;
  regiaoId?: number | null;
  status?: string;
}

export interface ColunaRelatorioDto {
  chave: string;
  titulo: string;
}

export interface RelatorioLogisticoResponse {
  tipo: TipoRelatorioLogistico;
  titulo: string;
  descricao: string;
  dataInicio: string;
  dataFim: string;
  geradoEm: string;
  totalRegistros: number;
  resumo: Record<string, unknown>;
  colunas: ColunaRelatorioDto[];
  linhas: Array<Record<string, unknown>>;
}

/** Formata data/hora local compativel com Jackson LocalDateTime (sem sufixo Z). */
export function toLocalDateTimeIso(date: Date = new Date()): string {
  const pad = (v: number) => String(v).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}
