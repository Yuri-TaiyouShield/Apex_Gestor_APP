import { Cliente, Produto } from './catalog.models';
import { CondicaoPagamento, FormaPagamento } from './sales-pdv.models';

export type StatusOrcamentoComercial = 'ABERTO' | 'ENVIADO' | 'APROVADO' | 'CONVERTIDO' | 'EXPIRADO' | 'CANCELADO';
export type StatusEntregaPedido = 'PENDENTE' | 'EM_SEPARACAO' | 'EM_ROTA' | 'ENTREGUE' | 'OCORRENCIA' | 'CANCELADA';

export interface OrcamentoComercialItem {
  idItem?: number;
  produtoId: number;
  produto?: Produto;
  descricao?: string;
  unidadeMedida?: string;
  quantidade: number;
  valorUnitario: number;
  descontoValor?: number;
  subtotal: number;
}

export interface OrcamentoComercial {
  idOrcamento?: number;
  numero?: string;
  clienteId: number;
  cliente?: Cliente;
  vendedorId?: number;
  vendedorNome?: string;
  status: StatusOrcamentoComercial;
  validadeAte?: string;
  condicaoPagamentoId?: number;
  condicaoPagamento?: CondicaoPagamento;
  observacoes?: string;
  valorBruto: number;
  valorDesconto: number;
  valorLiquido: number;
  vendaGeradaId?: number;
  criadoEm?: string;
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
