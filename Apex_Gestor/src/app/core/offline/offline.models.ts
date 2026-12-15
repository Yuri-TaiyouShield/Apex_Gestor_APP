import { UnidadeMedida } from '../models/catalog.models';
import { DescontoTipo } from '../models/sales-pdv.models';

export type OfflineCapability = 'OFFLINE_CAPABLE' | 'ONLINE_ONLY' | 'CONTINGENCY_CONDITIONAL';

export type OutboxStatus = 'PENDING' | 'SYNCING' | 'SYNCED' | 'CONFLICT' | 'FAILED';

export type LocalStorageEngine = 'electron-sqlite' | 'web-indexeddb' | 'capacitor-indexeddb' | 'memory';

export type OutboxOperationType =
  | 'PDV_PRE_VENDA'
  | 'PDV_VENDA_DIRETA'
  | 'CAIXA_RECEBIMENTO'
  | 'CAIXA_RECEBIMENTO_DINHEIRO'
  | 'CONTINGENCIA_NFCE';

export interface LocalStoreScope {
  empresaId: number;
  filialId: number;
  userLogin?: string;
}

export interface LocalDraftEnvelope<T> {
  scopeKey: string;
  updatedAt: number;
  draft: T;
}

export interface LocalStoreStatus {
  engine: LocalStorageEngine;
  dbPath?: string;
  schemaVersion: number;
  counts: {
    drafts: number;
    catalogItems: number;
    pendingOutbox: number;
    history: number;
  };
}

export interface CachedCatalogProduct {
  idProduto: number;
  descricao: string;
  codigoBarras?: string | null;
  codigoInterno?: string | null;
  unidadeMedida?: UnidadeMedida | string | null;
  permiteVendaFracionada?: boolean;
  permiteFracionado?: boolean;
  casasDecimaisQuantidade?: number;
  valorVenda: number;
  quantidadeEstoque: number;
  status?: number;
  _cachedAt?: number;
}

export interface SyncOutboxEnqueueInput<T = Record<string, unknown>> {
  id?: string;
  empresaId: number;
  filialId: number;
  terminalCodigo: string;
  operationType: OutboxOperationType | string;
  idempotencyKey?: string;
  endpoint: string;
  method?: string;
  fiscalMode?: OfflineCapability;
  payload: T;
}

export interface SyncOutboxRecord<T = Record<string, unknown>> {
  id: string;
  empresaId: number;
  filialId: number;
  terminalCodigo?: string;
  operationType: string;
  idempotencyKey: string;
  endpoint: string;
  method: string;
  payload: T;
  status: OutboxStatus;
  attempts: number;
  nextRetryAt: number;
  lastError: string | null;
  conflictCode?: string | null;
  serverOperacaoId?: number | null;
  receiptCode?: string | null;
  vendaId?: number | null;
  numeroVenda?: string | null;
  fiscalMode?: OfflineCapability;
  createdAt: number;
  updatedAt: number;
}

export interface SyncHistoryRecord {
  id: number;
  outboxId: string;
  empresaId: number;
  filialId: number;
  operationType: string;
  idempotencyKey: string;
  status: string;
  httpStatus: number | null;
  message: string | null;
  syncedAt: number;
}

export interface OfflinePolicyRule {
  operationType: string;
  capability: OfflineCapability;
  description: string;
}

export interface PdvDraftSplitPayment {
  formaPagamentoId: number;
  valor: number;
  numeroParcelas: number;
  bandeira?: string;
  observacao?: string;
}

export interface PdvCartDraftItemModel {
  produtoId: number;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
}

export const OFFLINE_OPERATION_POLICY: ReadonlyArray<OfflinePolicyRule> = [
  {
    operationType: 'PDV_DRAFT',
    capability: 'OFFLINE_CAPABLE',
    description: 'Rascunho local de carrinho, quantidades fracionadas, descontos e cliente.'
  },
  {
    operationType: 'CATALOG_LOOKUP',
    capability: 'OFFLINE_CAPABLE',
    description: 'Consulta local de catálogo por código de barras, código interno ou descrição.'
  },
  {
    operationType: 'PDV_PRE_VENDA',
    capability: 'OFFLINE_CAPABLE',
    description: 'Fila offline de pré-venda com UUID Idempotency-Key e reconciliação no servidor.'
  },
  {
    operationType: 'CASH_RECEIPT',
    capability: 'OFFLINE_CAPABLE',
    description: 'Impressão de recibo não fiscal e abertura de gaveta via ESC/POS ou simulador.'
  },
  {
    operationType: 'CAIXA_RECEBIMENTO_DINHEIRO',
    capability: 'OFFLINE_CAPABLE',
    description: 'Recebimento em dinheiro vinculado a sessão de caixa válida da filial.'
  },
  {
    operationType: 'CONTINGENCIA_NFCE',
    capability: 'CONTINGENCY_CONDITIONAL',
    description: 'NFC-e em contingência offline (tpEmis=9) SOMENTE com certificado A1 e CSC da UF válidos.'
  },
  {
    operationType: 'CREDIT_BUREAU',
    capability: 'ONLINE_ONLY',
    description: 'Consulta de crédito / bureau exige conexão online em tempo real.'
  },
  {
    operationType: 'PIX_WEBHOOK_CONFIRMATION',
    capability: 'ONLINE_ONLY',
    description: 'Confirmação de liquidação PIX via webhook bancário exige rede ativa.'
  },
  {
    operationType: 'TEF_ONLINE_AUTH',
    capability: 'ONLINE_ONLY',
    description: 'Autorização de cartão TEF / Pinpad online exige comunicação com adquirente.'
  },
  {
    operationType: 'NFE_55_STANDARD',
    capability: 'ONLINE_ONLY',
    description: 'Emissão de NF-e modelo 55 padrão exige transmissão síncrona à SEFAZ.'
  }
];

export function classifyOfflineOperation(operationType: string): OfflineCapability {
  const normalized = String(operationType || '').trim().toUpperCase();
  const match = OFFLINE_OPERATION_POLICY.find((rule) => rule.operationType === normalized);
  if (match) {
    return match.capability;
  }
  if (normalized === 'PDV_VENDA_DIRETA' || normalized === 'CAIXA_RECEBIMENTO') {
    return 'OFFLINE_CAPABLE';
  }
  if (normalized === 'NFCE_CONTINGENCY_OFFLINE') {
    return 'CONTINGENCY_CONDITIONAL';
  }
  return 'ONLINE_ONLY';
}
