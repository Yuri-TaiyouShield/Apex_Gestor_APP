import { ApexRole } from '../../core/models';
import {
  AcaoDestinoRetorno,
  CargaStatus,
  CatalogoRelatorioItemDto,
  CondicaoFisicaRetorno,
  ConferenciaStatus,
  DivergenciaResolucaoStatus,
  EncaminhamentoDivergencia,
  EncaminhamentoOcorrencia,
  EtapaHistoricoLogistico,
  ModalidadeEntrega,
  NotificacaoLogisticaCanal,
  NotificacaoLogisticaEventoTipo,
  NotificacaoOutboxStatus,
  OrdemEntregaStatus,
  OrigemEventoLogistico,
  ParadaStatus,
  SeparacaoItemStatus,
  SeparacaoStatus,
  StatusAgendamento,
  StatusOcorrenciaLogistica,
  StatusRetornoMercadoria,
  TipoDocumentoOrdem,
  TipoEntregaPod,
  TipoLoteSeparacao,
  TipoOcorrenciaLogistica
} from '../../core/models/logistics.models';
import { ApexBadgeTone } from '../../shared/ui/status-badge/apex-status-badge.component';

/** Roles com permissao LOGISTICS_CONFIG_MANAGE no backend (AuthorizationService). */
export const LOGISTICS_MANAGE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];

/** Roles com permissao FLEET_MANAGE / LOAD_PLAN / DELIVERY_SCHEDULE_MANAGE no backend. */
export const LOGISTICS_FLEET_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE'
];

/** Roles com permissao DELIVERY_SCHEDULE_CANCEL no backend. */
export const LOGISTICS_CANCEL_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR'
];

/** Roles com permissao DELIVERY_VIEW no backend (exclui ROLE_ADMIN_MASTER). */
export const LOGISTICS_SCHEDULE_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_ESTOQUISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE',
  'ROLE_MOTORISTA'
];

/** Roles com permissao PICKING_VIEW no backend (exclui ROLE_ADMIN_MASTER). */
export const LOGISTICS_PICKING_VIEW_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_ESTOQUISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE'
];

/** Roles com permissao PICKING_EXECUTE no backend. */
export const LOGISTICS_PICKING_EXECUTE_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_ESTOQUISTA',
  'ROLE_SEPARADOR'
];

/** Roles com permissao CONFERENCE_EXECUTE no backend. */
export const LOGISTICS_CONFERENCE_EXECUTE_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_ESTOQUISTA',
  'ROLE_CONFERENTE'
];

/** Roles com permissao CONFERENCE_APPROVE_DIVERGENCE no backend (AuthorizationService). */
export const LOGISTICS_DIVERGENCE_APPROVE_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR'
];

/** Roles com permissao LOADING_CONFIRM (retirada no balcao de expedicao e carregamento) no backend. */
export const LOGISTICS_COUNTER_PICKUP_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_ESTOQUISTA',
  'ROLE_CONFERENTE'
];

/** Roles com permissao DELIVERY_ORDER_ISSUE / LOAD_PLAN / MANIFEST_MANAGE / DISPATCH_AUTHORIZE no backend (sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_ORDER_ISSUE_ROLES: ApexRole[] = [...LOGISTICS_FLEET_ROLES];

/** Roles com permissao LOAD_PLAN / MANIFEST_MANAGE no backend (sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_LOAD_PLAN_ROLES: ApexRole[] = [...LOGISTICS_FLEET_ROLES];

/** Roles com permissao LOADING_CONFIRM (expedicao e carregamento) no backend (sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_LOADING_CONFIRM_ROLES: ApexRole[] = [...LOGISTICS_COUNTER_PICKUP_ROLES];

/** Roles com permissao DISPATCH_AUTHORIZE (autorizacao de saida e override de sobrecarga) no backend. */
export const LOGISTICS_DISPATCH_AUTHORIZE_ROLES: ApexRole[] = [...LOGISTICS_FLEET_ROLES];

/** Roles com permissao POD_REGISTER (chegada, evidencias, POD e questionario) no backend (AuthorizationService). */
export const LOGISTICS_POD_REGISTER_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_MOTORISTA'
];

/** Roles com acesso ao Painel do Motorista (/logistics/driver — destaque ROLE_MOTORISTA + gestores de frota/carga, sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_DRIVER_ROLES: ApexRole[] = [
  'ROLE_MOTORISTA',
  ...LOGISTICS_FLEET_ROLES
];

/** Roles com permissao OCCURRENCE_MANAGE no backend (AuthorizationService, sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_OCCURRENCE_MANAGE_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_MOTORISTA'
];

/** Roles com permissao OCCURRENCE_MANAGE ou CONFERENCE_EXECUTE (abrir e conferir retornos de mercadoria). */
export const LOGISTICS_CONFERENCE_RETURN_ROLES: ApexRole[] = [
  ...LOGISTICS_MANAGE_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE',
  'ROLE_MOTORISTA',
  'ROLE_ESTOQUISTA',
  'ROLE_CONFERENTE'
];

/** Roles autorizadas a devolver item integro ao estoque vendavel na triagem (DISPATCH_AUTHORIZE / CONFERENCE_APPROVE_DIVERGENCE / LOGISTICS_CANCEL_AUTHORIZE / STOCK_ADJUST). */
export const LOGISTICS_RETURN_STOCK_AUTH_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_ESTOQUISTA'
];

/** Roles com permissao LOGISTICS_REPORTS_VIEW no backend (AuthorizationService, sem ROLE_ADMIN_MASTER). */
export const LOGISTICS_REPORTS_VIEW_ROLES: ApexRole[] = [...LOGISTICS_FLEET_ROLES];

export const MODALIDADE_LABELS: Record<ModalidadeEntrega, string> = {
  RETIRADA_IMEDIATA: 'Retirada no Ato',
  RETIRADA_EXPEDICAO: 'Retira Expedição',
  ENTREGA_DOMICILIO: 'Entrega Domicílio'
};

export const MODALIDADE_SHORT_LABELS: Record<ModalidadeEntrega, string> = {
  RETIRADA_IMEDIATA: 'No Ato',
  RETIRADA_EXPEDICAO: 'Retira Expedição',
  ENTREGA_DOMICILIO: 'Entrega'
};

export const MODALIDADE_TONES: Record<ModalidadeEntrega, ApexBadgeTone> = {
  RETIRADA_IMEDIATA: 'success',
  RETIRADA_EXPEDICAO: 'warning',
  ENTREGA_DOMICILIO: 'info'
};

export const AGENDAMENTO_STATUS_LABELS: Record<StatusAgendamento, string> = {
  AGENDADO: 'Agendado',
  REAGENDADO: 'Reagendado',
  EM_SEPARACAO: 'Em Separação',
  PRONTO_RETIRADA: 'Pronto p/ Retirada',
  EM_ROTA: 'Em Rota',
  CONCLUIDO: 'Concluído',
  CANCELADO: 'Cancelado'
};

export const AGENDAMENTO_STATUS_TONES: Record<StatusAgendamento, ApexBadgeTone> = {
  AGENDADO: 'info',
  REAGENDADO: 'warning',
  EM_SEPARACAO: 'warning',
  PRONTO_RETIRADA: 'success',
  EM_ROTA: 'info',
  CONCLUIDO: 'success',
  CANCELADO: 'danger'
};

export function modalidadeLabel(modalidade?: ModalidadeEntrega | null): string {
  return modalidade ? (MODALIDADE_LABELS[modalidade] ?? modalidade) : 'Não definida';
}

export function modalidadeTone(modalidade?: ModalidadeEntrega | null): ApexBadgeTone {
  return modalidade ? (MODALIDADE_TONES[modalidade] ?? 'neutral') : 'neutral';
}

export function agendamentoStatusLabel(status?: StatusAgendamento | null): string {
  return status ? (AGENDAMENTO_STATUS_LABELS[status] ?? status) : '-';
}

export function agendamentoStatusTone(status?: StatusAgendamento | null): ApexBadgeTone {
  return status ? (AGENDAMENTO_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export const SEPARACAO_QUEUE_ORDER: readonly SeparacaoStatus[] = [
  'AGUARDANDO_LIBERACAO',
  'AGUARDANDO_SEPARACAO',
  'EM_SEPARACAO',
  'SEPARACAO_PARCIAL',
  'AGUARDANDO_CONFERENCIA',
  'COM_DIVERGENCIA',
  'SEPARACAO_CONCLUIDA',
  'AGUARDANDO_ORDEM_ENTREGA',
  'CANCELADA'
];

export const SEPARACAO_STATUS_LABELS: Record<SeparacaoStatus, string> = {
  AGUARDANDO_LIBERACAO: 'Aguardando Liberação',
  AGUARDANDO_SEPARACAO: 'Aguardando Separação',
  EM_SEPARACAO: 'Em Separação',
  SEPARACAO_PARCIAL: 'Separação Parcial',
  AGUARDANDO_CONFERENCIA: 'Aguardando Conferência',
  COM_DIVERGENCIA: 'Com Divergência',
  SEPARACAO_CONCLUIDA: 'Separação Concluída',
  AGUARDANDO_ORDEM_ENTREGA: 'Aguardando Ordem Entrega',
  CANCELADA: 'Cancelada'
};

export const SEPARACAO_STATUS_TONES: Record<SeparacaoStatus, ApexBadgeTone> = {
  AGUARDANDO_LIBERACAO: 'neutral',
  AGUARDANDO_SEPARACAO: 'info',
  EM_SEPARACAO: 'warning',
  SEPARACAO_PARCIAL: 'warning',
  AGUARDANDO_CONFERENCIA: 'info',
  COM_DIVERGENCIA: 'danger',
  SEPARACAO_CONCLUIDA: 'success',
  AGUARDANDO_ORDEM_ENTREGA: 'success',
  CANCELADA: 'danger'
};

export const TIPO_LOTE_LABELS: Record<TipoLoteSeparacao, string> = {
  INDIVIDUAL: 'Individual',
  AGRUPADA: 'Agrupada (Onda)',
  POR_LOCALIZACAO: 'Por Localização'
};

export const SEPARACAO_ITEM_STATUS_LABELS: Record<SeparacaoItemStatus, string> = {
  PENDENTE: 'Pendente',
  EM_SEPARACAO: 'Em Separação',
  SEPARADO: 'Separado',
  PARCIAL: 'Parcial',
  CONFERIDO: 'Conferido',
  DIVERGENTE: 'Divergente',
  CANCELADO: 'Cancelado'
};

export const SEPARACAO_ITEM_STATUS_TONES: Record<SeparacaoItemStatus, ApexBadgeTone> = {
  PENDENTE: 'neutral',
  EM_SEPARACAO: 'warning',
  SEPARADO: 'info',
  PARCIAL: 'warning',
  CONFERIDO: 'success',
  DIVERGENTE: 'danger',
  CANCELADO: 'danger'
};

export const CONFERENCIA_STATUS_LABELS: Record<ConferenciaStatus, string> = {
  EM_CONFERENCIA: 'Em Conferência',
  CONCLUIDA: 'Concluída',
  COM_DIVERGENCIA: 'Com Divergência',
  CANCELADA: 'Cancelada'
};

export const CONFERENCIA_STATUS_TONES: Record<ConferenciaStatus, ApexBadgeTone> = {
  EM_CONFERENCIA: 'warning',
  CONCLUIDA: 'success',
  COM_DIVERGENCIA: 'danger',
  CANCELADA: 'neutral'
};

export const DIVERGENCIA_STATUS_LABELS: Record<DivergenciaResolucaoStatus, string> = {
  PENDENTE: 'Pendente',
  APROVADA: 'Aprovada',
  REJEITADA: 'Rejeitada',
  RESOLVIDA: 'Resolvida'
};

export const DIVERGENCIA_STATUS_TONES: Record<DivergenciaResolucaoStatus, ApexBadgeTone> = {
  PENDENTE: 'danger',
  APROVADA: 'success',
  REJEITADA: 'warning',
  RESOLVIDA: 'success'
};

export const ENCAMINHAMENTO_DIVERGENCIA_OPTIONS: ReadonlyArray<{
  value: EncaminhamentoDivergencia;
  label: string;
}> = [
  { value: 'NOVA_SEPARACAO', label: 'Nova Separação' },
  { value: 'OUTRA_LOCALIZACAO', label: 'Outra Localização' },
  { value: 'TRANSFERENCIA_FILIAL', label: 'Transferência entre Filiais' },
  { value: 'REAGENDAMENTO', label: 'Reagendamento' },
  { value: 'ENTREGA_PARCIAL', label: 'Entrega Parcial' },
  { value: 'ANALISE_GESTOR', label: 'Análise do Gestor' },
  { value: 'CANCELAMENTO_AUTORIZADO', label: 'Cancelamento Autorizado' }
];

export function separacaoStatusLabel(status?: SeparacaoStatus | null): string {
  return status ? (SEPARACAO_STATUS_LABELS[status] ?? status) : '-';
}

export function separacaoStatusTone(status?: SeparacaoStatus | null): ApexBadgeTone {
  return status ? (SEPARACAO_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function tipoLoteLabel(tipo?: TipoLoteSeparacao | null): string {
  return tipo ? (TIPO_LOTE_LABELS[tipo] ?? tipo) : '-';
}

export function separacaoItemStatusLabel(status?: SeparacaoItemStatus | null): string {
  return status ? (SEPARACAO_ITEM_STATUS_LABELS[status] ?? status) : '-';
}

export function separacaoItemStatusTone(status?: SeparacaoItemStatus | null): ApexBadgeTone {
  return status ? (SEPARACAO_ITEM_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function conferenciaStatusLabel(status?: ConferenciaStatus | null): string {
  return status ? (CONFERENCIA_STATUS_LABELS[status] ?? status) : '-';
}

export function conferenciaStatusTone(status?: ConferenciaStatus | null): ApexBadgeTone {
  return status ? (CONFERENCIA_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function divergenciaStatusLabel(status?: DivergenciaResolucaoStatus | null): string {
  return status ? (DIVERGENCIA_STATUS_LABELS[status] ?? status) : '-';
}

export function divergenciaStatusTone(status?: DivergenciaResolucaoStatus | null): ApexBadgeTone {
  return status ? (DIVERGENCIA_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function encaminhamentoLabel(enc?: EncaminhamentoDivergencia | null): string {
  if (!enc) return '-';
  return ENCAMINHAMENTO_DIVERGENCIA_OPTIONS.find((opt) => opt.value === enc)?.label ?? enc;
}

// --- Lote 3: Ordens de Entrega, Cargas/Romaneios e Expedicao ---

export const ORDEM_ENTREGA_STATUS_LABELS: Record<OrdemEntregaStatus, string> = {
  PENDENTE: 'Pendente',
  AGENDADA: 'Agendada',
  EM_SEPARACAO: 'Em Separação',
  SEPARADA: 'Separada',
  AGUARDANDO_CARREGAMENTO: 'Aguard. Carregamento',
  CARREGADA: 'Carregada',
  EM_TRANSPORTE: 'Em Transporte',
  CHEGADA_DESTINO: 'Chegada Destino',
  PARCIALMENTE_ENTREGUE: 'Parcialmente Entregue',
  ENTREGUE: 'Entregue',
  NAO_REALIZADA: 'Não Realizada',
  EM_RETORNO: 'Em Retorno',
  REAGENDADA: 'Reagendada',
  CANCELADA: 'Cancelada'
};

export const ORDEM_ENTREGA_STATUS_TONES: Record<OrdemEntregaStatus, ApexBadgeTone> = {
  PENDENTE: 'neutral',
  AGENDADA: 'info',
  EM_SEPARACAO: 'warning',
  SEPARADA: 'info',
  AGUARDANDO_CARREGAMENTO: 'warning',
  CARREGADA: 'success',
  EM_TRANSPORTE: 'info',
  CHEGADA_DESTINO: 'info',
  PARCIALMENTE_ENTREGUE: 'warning',
  ENTREGUE: 'success',
  NAO_REALIZADA: 'danger',
  EM_RETORNO: 'warning',
  REAGENDADA: 'warning',
  CANCELADA: 'danger'
};

export const TIPO_DOCUMENTO_ORDEM_OPTIONS: ReadonlyArray<{ value: TipoDocumentoOrdem; label: string }> = [
  { value: 'NFE', label: 'NF-e' },
  { value: 'DANFE', label: 'DANFE' },
  { value: 'NFCE', label: 'NFC-e' },
  { value: 'VENDA', label: 'Pedido / Venda' },
  { value: 'ROMANEIO', label: 'Romaneio' },
  { value: 'POD', label: 'Comprovante (POD)' },
  { value: 'COMPLEMENTAR', label: 'Complementar' }
];

export const CARGA_STATUS_LABELS: Record<CargaStatus, string> = {
  PLANEJADA: 'Planejada',
  EM_CARREGAMENTO: 'Em Carregamento',
  CARREGADA: 'Carregada',
  EM_TRANSITO: 'Em Trânsito',
  EM_CONFERENCIA_RETORNO: 'Conf. Retorno',
  ENCERRADA: 'Encerrada',
  CANCELADA: 'Cancelada'
};

export const CARGA_STATUS_TONES: Record<CargaStatus, ApexBadgeTone> = {
  PLANEJADA: 'info',
  EM_CARREGAMENTO: 'warning',
  CARREGADA: 'success',
  EM_TRANSITO: 'info',
  EM_CONFERENCIA_RETORNO: 'warning',
  ENCERRADA: 'success',
  CANCELADA: 'danger'
};

export const PARADA_STATUS_LABELS: Record<ParadaStatus, string> = {
  PENDENTE: 'Pendente',
  EM_CARREGAMENTO: 'Em Carregamento',
  CARREGADA: 'Carregada',
  EM_TRANSITO: 'Em Trânsito',
  CHEGADA: 'Chegada',
  ENTREGUE: 'Entregue',
  PARCIAL: 'Parcial',
  NAO_REALIZADA: 'Não Realizada',
  CANCELADA: 'Cancelada'
};

export const PARADA_STATUS_TONES: Record<ParadaStatus, ApexBadgeTone> = {
  PENDENTE: 'neutral',
  EM_CARREGAMENTO: 'warning',
  CARREGADA: 'success',
  EM_TRANSITO: 'info',
  CHEGADA: 'info',
  ENTREGUE: 'success',
  PARCIAL: 'warning',
  NAO_REALIZADA: 'danger',
  CANCELADA: 'danger'
};

export function ordemEntregaStatusLabel(status?: OrdemEntregaStatus | null): string {
  return status ? (ORDEM_ENTREGA_STATUS_LABELS[status] ?? status) : '-';
}

export function ordemEntregaStatusTone(status?: OrdemEntregaStatus | null): ApexBadgeTone {
  return status ? (ORDEM_ENTREGA_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function tipoDocumentoOrdemLabel(tipo?: TipoDocumentoOrdem | null): string {
  if (!tipo) return '-';
  return TIPO_DOCUMENTO_ORDEM_OPTIONS.find((opt) => opt.value === tipo)?.label ?? tipo;
}

export function cargaStatusLabel(status?: CargaStatus | null): string {
  return status ? (CARGA_STATUS_LABELS[status] ?? status) : '-';
}

export function cargaStatusTone(status?: CargaStatus | null): ApexBadgeTone {
  return status ? (CARGA_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

export function paradaStatusLabel(status?: ParadaStatus | null): string {
  return status ? (PARADA_STATUS_LABELS[status] ?? status) : '-';
}

export function paradaStatusTone(status?: ParadaStatus | null): ApexBadgeTone {
  return status ? (PARADA_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

// --- Lote 4: Timeline Cronologica, POD, Origem de Eventos e Notificacoes Outbox ---

export const ETAPA_HISTORICO_ORDER: readonly EtapaHistoricoLogistico[] = [
  'PEDIDO_APROVADO',
  'ENTREGA_AGENDADA',
  'AGUARDANDO_SEPARACAO',
  'EM_SEPARACAO',
  'SEPARACAO_CONCLUIDA',
  'CONFERENCIA_CONCLUIDA',
  'ORDEM_EMITIDA',
  'AGUARDANDO_CARREGAMENTO',
  'CARREGAMENTO_CONCLUIDO',
  'EM_TRANSPORTE',
  'CHEGADA_DESTINO',
  'ENTREGA_PARCIAL',
  'ENTREGA_CONCLUIDA',
  'ENTREGA_NAO_REALIZADA',
  'EM_RETORNO',
  'REAGENDADA',
  'CANCELADA'
];

export const ETAPA_HISTORICO_LABELS: Record<EtapaHistoricoLogistico, string> = {
  PEDIDO_APROVADO: 'Pedido Aprovado',
  ENTREGA_AGENDADA: 'Entrega Agendada',
  AGUARDANDO_SEPARACAO: 'Aguardando Separação',
  EM_SEPARACAO: 'Em Separação',
  SEPARACAO_CONCLUIDA: 'Separação Concluída',
  CONFERENCIA_CONCLUIDA: 'Conferência Concluída',
  ORDEM_EMITIDA: 'Ordem Emitida',
  AGUARDANDO_CARREGAMENTO: 'Aguardando Carregamento',
  CARREGAMENTO_CONCLUIDO: 'Carregamento Concluído',
  EM_TRANSPORTE: 'Em Transporte',
  CHEGADA_DESTINO: 'Chegada ao Destino',
  ENTREGA_PARCIAL: 'Entrega Parcial',
  ENTREGA_CONCLUIDA: 'Entrega Concluída',
  ENTREGA_NAO_REALIZADA: 'Entrega Não Realizada',
  EM_RETORNO: 'Em Retorno',
  REAGENDADA: 'Reagendada',
  CANCELADA: 'Cancelada'
};

export const ETAPA_HISTORICO_TONES: Record<EtapaHistoricoLogistico, ApexBadgeTone> = {
  PEDIDO_APROVADO: 'info',
  ENTREGA_AGENDADA: 'info',
  AGUARDANDO_SEPARACAO: 'neutral',
  EM_SEPARACAO: 'warning',
  SEPARACAO_CONCLUIDA: 'success',
  CONFERENCIA_CONCLUIDA: 'success',
  ORDEM_EMITIDA: 'info',
  AGUARDANDO_CARREGAMENTO: 'warning',
  CARREGAMENTO_CONCLUIDO: 'success',
  EM_TRANSPORTE: 'info',
  CHEGADA_DESTINO: 'info',
  ENTREGA_PARCIAL: 'warning',
  ENTREGA_CONCLUIDA: 'success',
  ENTREGA_NAO_REALIZADA: 'danger',
  EM_RETORNO: 'warning',
  REAGENDADA: 'warning',
  CANCELADA: 'danger'
};

export const ORIGEM_EVENTO_LABELS: Record<OrigemEventoLogistico, string> = {
  WEB: 'Web',
  MOBILE_MOTORISTA: 'Mobile Motorista',
  SISTEMA: 'Sistema'
};

export const TIPO_ENTREGA_POD_LABELS: Record<TipoEntregaPod, string> = {
  INTEGRAL: 'Entrega Integral',
  PARCIAL: 'Entrega Parcial'
};

export const TIPO_ENTREGA_POD_TONES: Record<TipoEntregaPod, ApexBadgeTone> = {
  INTEGRAL: 'success',
  PARCIAL: 'warning'
};

export const NOTIFICACAO_EVENTO_LABELS: Record<NotificacaoLogisticaEventoTipo, string> = {
  ENTREGA_AGENDADA: 'Entrega Agendada',
  AGENDAMENTO_ALTERADO: 'Agendamento Alterado',
  ENTREGA_CONFIRMADA: 'Entrega Confirmada',
  ENTREGA_EM_TRANSPORTE: 'Entrega em Transporte',
  ENTREGA_CONCLUIDA: 'Entrega Concluída',
  ENTREGA_NAO_REALIZADA: 'Entrega Não Realizada',
  REAGENDAMENTO: 'Reagendamento'
};

export const NOTIFICACAO_CANAL_LABELS: Record<NotificacaoLogisticaCanal, string> = {
  IN_APP: 'In-App',
  EMAIL: 'E-mail',
  WHATSAPP: 'WhatsApp'
};

export const NOTIFICACAO_STATUS_LABELS: Record<NotificacaoOutboxStatus, string> = {
  PENDENTE: 'Pendente',
  ENVIADA: 'Enviada',
  FALHA: 'Falha',
  DEAD_LETTER: 'Dead Letter',
  IGNORADA_SEM_INTEGRACAO: 'Ignorada (Sem Integração)'
};

export const NOTIFICACAO_STATUS_TONES: Record<NotificacaoOutboxStatus, ApexBadgeTone> = {
  PENDENTE: 'info',
  ENVIADA: 'success',
  FALHA: 'danger',
  DEAD_LETTER: 'danger',
  IGNORADA_SEM_INTEGRACAO: 'neutral'
};

export function etapaHistoricoLabel(etapa?: EtapaHistoricoLogistico | null): string {
  return etapa ? (ETAPA_HISTORICO_LABELS[etapa] ?? etapa) : '-';
}

export function etapaHistoricoTone(etapa?: EtapaHistoricoLogistico | null): ApexBadgeTone {
  return etapa ? (ETAPA_HISTORICO_TONES[etapa] ?? 'neutral') : 'neutral';
}

export function origemEventoLabel(origem?: OrigemEventoLogistico | null): string {
  return origem ? (ORIGEM_EVENTO_LABELS[origem] ?? origem) : '-';
}

export function tipoEntregaPodLabel(tipo?: TipoEntregaPod | null): string {
  return tipo ? (TIPO_ENTREGA_POD_LABELS[tipo] ?? tipo) : '-';
}

export function tipoEntregaPodTone(tipo?: TipoEntregaPod | null): ApexBadgeTone {
  return tipo ? (TIPO_ENTREGA_POD_TONES[tipo] ?? 'neutral') : 'neutral';
}

export function notificacaoEventoLabel(evento?: NotificacaoLogisticaEventoTipo | null): string {
  return evento ? (NOTIFICACAO_EVENTO_LABELS[evento] ?? evento) : '-';
}

export function notificacaoCanalLabel(canal?: NotificacaoLogisticaCanal | null): string {
  return canal ? (NOTIFICACAO_CANAL_LABELS[canal] ?? canal) : '-';
}

export function notificacaoStatusLabel(status?: NotificacaoOutboxStatus | null): string {
  return status ? (NOTIFICACAO_STATUS_LABELS[status] ?? status) : '-';
}

export function notificacaoStatusTone(status?: NotificacaoOutboxStatus | null): ApexBadgeTone {
  return status ? (NOTIFICACAO_STATUS_TONES[status] ?? 'neutral') : 'neutral';
}

// --- Lote 5: Ocorrencias, Retornos/Triagem Fisica e 20 Relatorios ---

export const STATUS_OCORRENCIA_LABELS: Record<StatusOcorrenciaLogistica, string> = {
  ABERTA: 'Aberta',
  EM_TRATAMENTO: 'Em Tratamento',
  RESOLVIDA: 'Resolvida',
  CANCELADA: 'Cancelada'
};

export const STATUS_OCORRENCIA_TONES: Record<StatusOcorrenciaLogistica, ApexBadgeTone> = {
  ABERTA: 'danger',
  EM_TRATAMENTO: 'warning',
  RESOLVIDA: 'success',
  CANCELADA: 'neutral'
};

export const ENCAMINHAMENTO_OCORRENCIA_OPTIONS: ReadonlyArray<{
  value: EncaminhamentoOcorrencia;
  label: string;
}> = [
  { value: 'REAGENDAR', label: 'Reagendar Entrega' },
  { value: 'RETORNAR_FILIAL', label: 'Retornar à Filial' },
  { value: 'NOVA_SEPARACAO', label: 'Nova Separação' },
  { value: 'ANALISE_GESTOR', label: 'Análise do Gestor' },
  { value: 'CANCELAR_ORDEM', label: 'Cancelar Ordem' },
  { value: 'ABRIR_DEVOLUCAO', label: 'Abrir Devolução' },
  { value: 'RESOLVIDA_NO_LOCAL', label: 'Resolvida no Local' }
];

export const TIPO_OCORRENCIA_OPTIONS: ReadonlyArray<{
  value: TipoOcorrenciaLogistica;
  label: string;
}> = [
  { value: 'CLIENTE_AUSENTE', label: 'Cliente Ausente' },
  { value: 'ENDERECO_INCORRETO', label: 'Endereço Incorreto' },
  { value: 'RECUSA_TOTAL', label: 'Recusa Total' },
  { value: 'RECUSA_PARCIAL', label: 'Recusa Parcial' },
  { value: 'AVARIA_TRANSPORTE', label: 'Avaria no Transporte' },
  { value: 'PRODUTO_DIVERGENTE', label: 'Produto Divergente' },
  { value: 'PROBLEMA_VEICULO', label: 'Problema no Veículo' },
  { value: 'REAGENDAMENTO_SOLICITADO', label: 'Reagendamento Solicitado' },
  { value: 'ENTREGA_PARCIAL', label: 'Entrega Parcial' },
  { value: 'ATRASO_ROTA', label: 'Atraso na Rota' },
  { value: 'OUTROS', label: 'Outros' }
];

export const STATUS_RETORNO_LABELS: Record<StatusRetornoMercadoria, string> = {
  AGUARDANDO_CONFERENCIA: 'Aguardando Conferência',
  EM_CONFERENCIA: 'Em Conferência',
  CONCLUIDO: 'Concluído',
  CANCELADO: 'Cancelado'
};

export const STATUS_RETORNO_TONES: Record<StatusRetornoMercadoria, ApexBadgeTone> = {
  AGUARDANDO_CONFERENCIA: 'warning',
  EM_CONFERENCIA: 'info',
  CONCLUIDO: 'success',
  CANCELADO: 'danger'
};

export const CONDICAO_FISICA_RETORNO_OPTIONS: ReadonlyArray<{
  value: CondicaoFisicaRetorno;
  label: string;
}> = [
  { value: 'INTEGRO_COMERCIALIZAVEL', label: 'Íntegro Comercializável' },
  { value: 'AVARIADO', label: 'Avariado' },
  { value: 'INCOMPLETO', label: 'Incompleto' },
  { value: 'QUARENTENA', label: 'Quarentena' },
  { value: 'AGUARDANDO_AVALIACAO', label: 'Aguardando Avaliação' }
];

export const ACAO_DESTINO_RETORNO_OPTIONS: ReadonlyArray<{
  value: AcaoDestinoRetorno;
  label: string;
}> = [
  { value: 'REAGENDAR', label: 'Reagendar Entrega (Custódia)' },
  { value: 'DEVOLVER_ESTOQUE', label: 'Devolver ao Estoque Vendável' },
  { value: 'REGISTRAR_AVARIA', label: 'Registrar Avaria (Auditoria)' },
  { value: 'REGISTRAR_PERDA', label: 'Registrar Perda (Auditoria)' },
  { value: 'QUARENTENA', label: 'Manter em Quarentena' },
  { value: 'AGUARDANDO_AVALIACAO', label: 'Aguardando Avaliação' }
];

export const TIPO_RELATORIO_LOGISTICO_FALLBACK: ReadonlyArray<CatalogoRelatorioItemDto> = [
  { tipo: 'ENTREGAS_PERIODO', titulo: 'Entregas por Período', descricao: 'Visão consolidada de todas as ordens de entrega no período' },
  { tipo: 'ENTREGAS_ATRASADAS', titulo: 'Entregas Atrasadas', descricao: 'Ordens de entrega com prazo vencido ou entregues fora do prazo' },
  { tipo: 'ENTREGAS_PARCIAIS', titulo: 'Entregas Parciais', descricao: 'Ordens com entrega parcial e saldos pendentes' },
  { tipo: 'ENTREGAS_CANCELADAS', titulo: 'Entregas Canceladas', descricao: 'Ordens de entrega canceladas e motivos registrados' },
  { tipo: 'ENTREGAS_POR_MOTORISTA', titulo: 'Entregas por Motorista', descricao: 'Desempenho, volume de entregas e pontualidade por motorista' },
  { tipo: 'ENTREGAS_POR_VEICULO', titulo: 'Entregas por Veículo', descricao: 'Utilização, viagens e ocupação média por veículo' },
  { tipo: 'ENTREGAS_POR_REGIAO', titulo: 'Entregas por Região', descricao: 'Volume de ordens, concluídas e atrasos por região de entrega' },
  { tipo: 'ENTREGAS_POR_CLIENTE', titulo: 'Entregas por Cliente', descricao: 'Histórico de entregas, peso e frete agrupado por cliente' },
  { tipo: 'PEDIDOS_SEM_AGENDAMENTO', titulo: 'Pedidos sem Agendamento', descricao: 'Vendas de entrega em domicílio ainda sem agendamento logístico' },
  { tipo: 'AGENDAMENTOS_CAPACIDADE', titulo: 'Agendamentos e Capacidade', descricao: 'Agendamentos logísticos por data, modalidade e status' },
  { tipo: 'SEPARACAO_PRODUTIVIDADE', titulo: 'Produtividade de Separação', descricao: 'Linhas/h, UPH e acuracidade por separador' },
  { tipo: 'DIVERGENCIAS_SEPARACAO', titulo: 'Divergências de Separação', descricao: 'Divergências registradas na separação/conferência e resolução' },
  { tipo: 'CARGAS_ROMANEIOS', titulo: 'Cargas e Romaneios', descricao: 'Romaneios emitidos, ocupação peso/cubagem e sobrecargas' },
  { tipo: 'OCORRENCIAS_POR_MOTIVO', titulo: 'Ocorrências por Motivo', descricao: 'Ocorrências logísticas agrupadas por tipo, motivo e encaminhamento' },
  { tipo: 'RETORNOS_DEVOLUCOES', titulo: 'Retornos e Devoluções', descricao: 'Retornos de mercadoria, triagem física e pendência financeira' },
  { tipo: 'AVARIAS_PERDAS_TRANSPORTE', titulo: 'Avarias e Perdas no Transporte', descricao: 'Itens retornados com avaria ou perda e impacto de custo' },
  { tipo: 'COMPROVANTES_POD', titulo: 'Comprovantes de Entrega (POD)', descricao: 'Comprovantes digitais registrados, tipo de entrega e satisfação' },
  { tipo: 'CUSTO_FRETE_LOGISTICO', titulo: 'Custo Logístico e Frete', descricao: 'Análise de valor de frete e custo médio por entrega e carga' },
  { tipo: 'SLA_OTIF_PERIODO', titulo: 'SLA, OTIF e Lead Time', descricao: 'Consolidado de OTIF, On-Time, In-Full, Fill Rates e Lead Time' },
  { tipo: 'CUSTODIA_ESTOQUE_LOGISTICO', titulo: 'Custódia Logística de Estoque', descricao: 'Movimentos de custódia: reserva, expedição, trânsito e retorno' }
];

export function statusOcorrenciaLabel(status?: StatusOcorrenciaLogistica | null): string {
  return status ? (STATUS_OCORRENCIA_LABELS[status] ?? status) : '-';
}

export function statusOcorrenciaTone(status?: StatusOcorrenciaLogistica | null): ApexBadgeTone {
  return status ? (STATUS_OCORRENCIA_TONES[status] ?? 'neutral') : 'neutral';
}

export function encaminhamentoOcorrenciaLabel(enc?: EncaminhamentoOcorrencia | null): string {
  if (!enc) return '-';
  return ENCAMINHAMENTO_OCORRENCIA_OPTIONS.find((opt) => opt.value === enc)?.label ?? enc;
}

export function tipoOcorrenciaLabel(tipo?: string | null): string {
  if (!tipo) return '-';
  return TIPO_OCORRENCIA_OPTIONS.find((opt) => opt.value === tipo)?.label ?? tipo;
}

export function statusRetornoLabel(status?: StatusRetornoMercadoria | null): string {
  return status ? (STATUS_RETORNO_LABELS[status] ?? status) : '-';
}

export function statusRetornoTone(status?: StatusRetornoMercadoria | null): ApexBadgeTone {
  return status ? (STATUS_RETORNO_TONES[status] ?? 'neutral') : 'neutral';
}

export function condicaoFisicaRetornoLabel(cond?: CondicaoFisicaRetorno | null): string {
  if (!cond) return '-';
  return CONDICAO_FISICA_RETORNO_OPTIONS.find((opt) => opt.value === cond)?.label ?? cond;
}

export function acaoDestinoRetornoLabel(acao?: AcaoDestinoRetorno | null): string {
  if (!acao) return '-';
  return ACAO_DESTINO_RETORNO_OPTIONS.find((opt) => opt.value === acao)?.label ?? acao;
}
