import { Produto } from './catalog.models';
import type { ModalidadeEntrega } from './logistics.models';

export interface FormaPagamento {
  idFormaPagamento?: number;
  nome: string;
  descricao?: string;
  tipoPagamento?: number;
  status?: number;
  geraRecebivel?: boolean;
  baixaAutomatica?: boolean;
  permiteParcelamento?: boolean;
  maxParcelas?: number;
  prazoRepasseDias?: number;
  taxaPercentualPadrao?: number;
  aceitaTroco?: boolean;
  modalidadePadrao?: string;
}

export interface CondicaoPagamento {
  idCondicaoPagamento?: number;
  nome: string;
  tipoPagamento: string;
  quantidadeParcelas: number;
  prazoDias: number;
  percentual: number;
  restricoes?: string;
  status?: number;
  empresaId?: number;
  filialId?: number;
}

export interface CaixaMovimentacao {
  idCaixaMovimentacao?: number;
  tipo: string;
  modalidade?: string;
  valor: number;
  observacao?: string;
  referenciaTipo?: string;
  referenciaId?: number;
  empresaId?: number;
  filialId?: number;
  terminalId?: number;
  criadoEm: string;
}

export interface CaixaTerminal {
  idCaixaTerminal: number;
  empresaId: number;
  filialId: number;
  codigo: string;
  nome: string;
  status: number;
  criadoEm: string;
  possuiSessaoAberta?: boolean;
  operadorAtualLogin?: string;
}

export interface CaixaSessao {
  idCaixaSessao: number;
  operadorLogin: string;
  empresaId?: number;
  filialId?: number;
  operacaoFilialId?: number;
  terminalId?: number;
  terminalCodigo?: string;
  terminalNome?: string;
  status: 'ABERTO' | 'FECHADO';
  saldoInicial: number;
  totalVendas: number;
  totalSuprimentos: number;
  totalSangrias: number;
  saldoAtual: number;
  saldoFinal?: number;
  saldoInformado?: number;
  diferencaFechamento?: number;
  totalVendasDinheiro?: number;
  totalVendasPix?: number;
  totalVendasCartao?: number;
  totalVendasOutros?: number;
  totalEstornos?: number;
  conferidoDinheiro?: number;
  conferidoPix?: number;
  conferidoCartao?: number;
  conferidoOutros?: number;
  conferenciaConfirmada?: boolean;
  justificativaFechamento?: string;
  observacaoAbertura?: string;
  abertoEm: string;
  fechadoEm?: string;
  movimentacoes: CaixaMovimentacao[];
  resumoPagamentos: Array<{ formaPagamentoId: number; nome: string; total: number; quantidadePagamentos: number }>;
}

export interface CaixaOperacaoConferencia {
  idCaixaOperacao: number;
  empresaId: number;
  filialId: number;
  filialCnpj?: string;
  status: 'ABERTA' | 'FECHADA' | 'FECHAMENTO_ADMINISTRATIVO';
  abertoPor: string;
  abertoEm: string;
  fechadoPor?: string;
  fechadoEm?: string;
  totalEsperadoDinheiro: number;
  totalEsperadoPix: number;
  totalEsperadoCartao: number;
  totalEsperadoOutros: number;
  totalSuprimentos?: number;
  totalSangrias?: number;
  totalEstornos?: number;
  totalConferidoDinheiro?: number;
  totalConferidoPix?: number;
  totalConferidoCartao?: number;
  totalConferidoOutros?: number;
  totalDiferenca?: number;
  conferenciaConfirmada?: boolean;
  justificativaFechamento?: string;
  quantidadeCaixasAbertos: number;
  quantidadeCaixasFechados: number;
  impedimentosFechamento?: string[];
  sessoes: CaixaSessao[];
}

export type VendaStatus = 'RASCUNHO' | 'EM_ATENDIMENTO' | 'AGUARDANDO_CAIXA' | 'EM_PAGAMENTO' |
  'PAGA' | 'FINALIZADA' | 'CANCELADA' | 'DEVOLVIDA' | 'TROCA_PARCIAL' | 'TROCA_TOTAL';

export type DescontoTipo = 'NENHUM' | 'PERCENTUAL' | 'VALOR';

export interface VendaItem {
  produtoId: number;
  descricao: string;
  quantidade: number;
  precoUnitario: number;
  precoTotal: number;
  descontoTipo?: DescontoTipo;
  descontoValor?: number;
  descontoPercentual?: number;
  modalidadeEntrega?: ModalidadeEntrega;
  qtdRetiradaImediata?: number;
  qtdRetiradaExpedicao?: number;
  qtdEntregaDomicilio?: number;
}

export interface VendaPagamentoDetalhe {
  idVendaPagamento?: number;
  formaPagamentoId: number;
  nome: string;
  valorPago: number;
  numeroParcelas: number;
  creditoId?: number;
  modalidadeFinanceira?: string;
  statusPagamento?: string;
  geraContasReceber?: boolean;
  movimentaCaixaFisico?: boolean;
  taxaPercentual?: number;
  valorTaxa?: number;
  valorLiquidoEstimado?: number;
  bandeira?: string;
  codigoAutorizacao?: string;
  nsu?: string;
  dataVencimento?: string;
  observacao?: string;
}

export interface Venda {
  idVenda: number;
  numeroVenda?: string;
  clienteId: number;
  clienteNome: string;
  usuarioId: number;
  usuarioNome: string;
  status: VendaStatus;
  valorBruto?: number;
  valorTotal: number;
  desconto: number;
  descontoTipo?: DescontoTipo;
  descontoPercentual?: number;
  motivoDesconto?: string;
  observacao?: string;
  observacaoEntrega?: string;
  observacaoFinanceira?: string;
  valorFrete?: number;
  tipoEntrega?: ModalidadeEntrega;
  enderecoEntregaId?: number | null;
  valorPagoParcial?: number;
  valorSaldoPendente?: number;
  empresaId: number;
  filialId: number;
  filialCnpj?: string;
  caixaSessaoId?: number;
  condicaoPagamentoId?: number;
  formaPagamentoRealId?: number;
  valorRecebido?: number;
  troco?: number;
  diferenca?: number;
  dataVenda: string;
  enviadoCaixaEm?: string;
  recebidoCaixaEm?: string;
  finalizadoEm?: string;
  motivoRecusa?: string;
  itens: VendaItem[];
  pagamentos: VendaPagamentoDetalhe[];
}

export interface RecebimentoPagamento {
  formaPagamentoId: number;
  valor: number;
  numeroParcelas?: number;
  creditoId?: number;
  taxaPercentual?: number;
  bandeira?: string;
  codigoAutorizacao?: string;
  nsu?: string;
  dataVencimento?: string;
  observacao?: string;
}

export interface RecebimentoVendaPayload {
  pagamentos: RecebimentoPagamento[];
  permitirSaldoPendente?: boolean;
  dataVencimentoSaldo?: string;
  parcelasSaldoPendente?: number;
  observacaoRecebimento?: string;
}

export interface CreditoCliente {
  idCredito: number;
  clienteId: number;
  vendaOrigemId: number;
  devolucaoId: number;
  valorOriginal: number;
  saldo: number;
  status: string;
  empresaId: number;
  filialId: number;
  criadoEm: string;
}

export interface DashboardVendedor {
  meta: number;
  metaConfigurada: boolean;
  vendidoHoje: number;
  vendidoMes: number;
  vendasHoje: number;
  vendasMes: number;
  itensHoje: number;
  itensMes: number;
  faltanteMeta: number;
  percentualMeta: number;
  ticketMedio: number;
  aguardandoCaixa: number;
  finalizadasCaixa: number;
  recusadasCaixa: number;
  canceladasOuDevolvidas: number;
  ultimasVendas: Array<{ idVenda: number; numeroVenda?: string; status: VendaStatus; total: number; dataVenda: string }>;
}

export interface VendaDevolucaoRequest {
  tipo: 'TOTAL' | 'PARCIAL' | 'TROCA';
  motivo: string;
  itens: Array<{ produtoOriginalId: number; produtoNovoId?: number; quantidade: number }>;
}

export interface CartItem {
  produto: Produto;
  quantidade: number;
}

export interface CheckoutPayment {
  formaPagamentoId: number;
  nome: string;
  valorPago: number;
}

export interface CaixaFecharSessaoPayload {
  valor?: number;
  conferidoDinheiro?: number;
  conferidoPix?: number;
  conferidoCartao?: number;
  conferidoOutros?: number;
  conferenciaConfirmada?: boolean;
  justificativa?: string;
}

export interface CaixaFecharOperacaoPayload {
  totalConferidoDinheiro: number;
  totalConferidoPix: number;
  totalConferidoCartao: number;
  totalConferidoOutros: number;
  conferenciaConfirmada: boolean;
  justificativaFechamento?: string;
  excecaoAdministrativa?: boolean;
}
