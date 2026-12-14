import { Cliente, Produto } from './catalog.models';
import type { ModalidadeEntrega } from './logistics.models';
import { PageQueryParams } from './pagination.models';
import { CondicaoPagamento, FormaPagamento } from './sales-pdv.models';

export type StatusOrcamentoComercial =
  | 'RASCUNHO'
  | 'ABERTO'
  | 'ENVIADO'
  | 'APROVADO'
  | 'RECUSADO'
  | 'CONVERTIDO'
  | 'EXPIRADO'
  | 'CANCELADO';

export type StatusEntregaPedido = 'PENDENTE' | 'EM_SEPARACAO' | 'EM_ROTA' | 'ENTREGUE' | 'OCORRENCIA' | 'CANCELADA';

export interface OrcamentoComercialItem {
  id?: number;
  idItem?: number;
  ordem?: number;
  produtoId?: number | null;
  produto?: Produto;
  codigoItem?: string | null;
  descricaoItem: string;
  /** Alias legado para compatibilidade com rascunhos locais. */
  descricao?: string;
  unidadeMedida?: string;
  quantidade: number;
  valorUnitario: number;
  descontoPercentual?: number;
  valorDesconto?: number;
  valorTotal: number;
  /** Alias legado. */
  subtotal?: number;
}

export interface OrcamentoComercial {
  id: number;
  empresaId?: number;
  filialId?: number;
  numeroOrcamento: string;
  clienteId?: number | null;
  cliente?: Cliente;
  clienteNome: string;
  clienteDocumento?: string | null;
  clienteTelefone?: string | null;
  vendedorUsuarioId?: number;
  vendedorNome?: string;
  validade: string;
  descontoAutorizado?: number;
  descontoAplicadoPct?: number;
  valorBruto: number;
  valorDesconto: number;
  valorFrete: number;
  valorLiquido: number;
  modalidadeEntrega?: ModalidadeEntrega | null;
  prazoEntregaDias?: number | null;
  status: StatusOrcamentoComercial;
  vendaConvertidaId?: number | null;
  whatsappMensagemId?: string | null;
  whatsappStatus?: string | null;
  condicaoPagamentoId?: number;
  condicaoPagamento?: CondicaoPagamento;
  condicaoPagamentoDescricao?: string | null;
  observacoes?: string | null;
  criadoPor?: string | null;
  criadoEm?: string;
  aprovadoPor?: string | null;
  aprovadoEm?: string | null;
  convertidoEm?: string | null;
  atualizadoEm?: string | null;
  itens: OrcamentoComercialItem[];
}

export interface OrcamentoComercialItemRequest {
  produtoId?: number | null;
  codigoItem?: string | null;
  descricaoItem: string;
  unidadeMedida?: string;
  quantidade: number;
  valorUnitario: number;
  descontoPercentual?: number;
}

export interface CriarOrcamentoComercialRequest {
  clienteId?: number | null;
  clienteNome: string;
  clienteDocumento?: string | null;
  clienteTelefone?: string | null;
  vendedorUsuarioId?: number | null;
  validade: string;
  descontoAutorizadoPct?: number;
  descontoGeralPct?: number;
  valorFrete?: number;
  condicaoPagamentoDescricao?: string | null;
  modalidadeEntrega?: ModalidadeEntrega | null;
  prazoEntregaDias?: number | null;
  observacoes?: string | null;
  itens: OrcamentoComercialItemRequest[];
  idempotencyKey?: string;
}

export type AtualizarOrcamentoComercialRequest = CriarOrcamentoComercialRequest;

export interface OrcamentoListQuery extends PageQueryParams {
  status?: StatusOrcamentoComercial | '';
  clienteId?: number;
  dataInicio?: string;
  dataFim?: string;
}

export interface OrcamentoConversaoVendaPayload {
  orcamentoId: number;
  numeroOrcamento: string;
  vendaConvertidaId: number;
  numeroVenda?: string | null;
  clienteId?: number | null;
  vendedorUsuarioId?: number | null;
  valorBruto: number;
  valorDesconto: number;
  valorFrete: number;
  valorLiquido: number;
  modalidadeEntrega?: ModalidadeEntrega | null;
  prazoEntregaDias?: number | null;
  status: StatusOrcamentoComercial;
  jaConvertidoIdempotente: boolean;
  itens: OrcamentoComercialItem[];
}

export interface ComissaoVendedor {
  idComissao?: number;
  vendedorId: number;
  vendedorNome: string;
  vendaId: number;
  valorBaseVenda: number;
  percentualComissao: number;
  valorComissao: number;
  status: 'PENDENTE' | 'APROVADA' | 'PAGA' | 'ESTORNADA';
  competencia?: string;
  pagoEm?: string;
}

export interface CrediarioParcela {
  numeroParcela: number;
  totalParcelas: number;
  vencimento: string;
  valorParcela: number;
  valorPago?: number;
  status: 'ABERTA' | 'PAGA' | 'ATRASADA' | 'CANCELADA';
  formaPagamento?: FormaPagamento;
}

export interface CrediarioCarne {
  vendaId: number;
  clienteId: number;
  clienteNome: string;
  clienteDocumento?: string;
  limiteCredito?: number;
  saldoDevedorTotal: number;
  parcelas: CrediarioParcela[];
}

export interface EntregaPedido {
  idEntrega?: number;
  vendaId: number;
  clienteNome: string;
  enderecoResumo: string;
  status: StatusEntregaPedido;
  entregadorNome?: string;
  previsaoEntrega?: string;
  entregueEm?: string;
  observacao?: string;
}
