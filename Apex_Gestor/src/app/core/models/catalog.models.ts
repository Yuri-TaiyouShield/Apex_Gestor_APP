import { Endereco } from './common.models';

export type UnidadeMedida = 'UN' | 'KG' | 'G' | 'L' | 'ML' | 'M' | 'CM' | 'M2' | 'CX' | 'PCT' | 'DZ' | 'PAR';

export interface ProdutoUnidadeConversao {
  idConversao?: number;
  unidadeOrigem: UnidadeMedida | string;
  unidadeDestino: UnidadeMedida | string;
  fatorConversao: number;
  codigoBarras?: string;
  ativo?: boolean;
}

export interface EstoqueMovimentacao {
  idMovimentacao?: number;
  produtoId: number;
  produtoDescricao?: string;
  tipo: 'ENTRADA' | 'SAIDA' | 'AJUSTE' | 'TRANSFERENCIA' | 'DEVOLUCAO';
  quantidade: number;
  saldoAnterior?: number;
  saldoAtual?: number;
  motivo?: string;
  documentoReferencia?: string;
  filialId?: number;
  usuarioNome?: string;
  dataMovimentacao?: string;
}

export interface Categoria {
  idCategoria?: number;
  descricao: string;
  status?: number;
}

export interface GrupoProduto {
  idGrupoProduto?: number;
  nome: string;
  descricao?: string;
  status?: number;
}

export interface Fornecedor {
  idFornecedor?: number;
  status?: number;
  razaoSocial: string;
  nomeFantasia?: string;
  cnpj: string;
  telefone?: string;
  celular?: string;
  email?: string;
  inscricaoEstadual?: string;
  situacaoFiscal?: string;
  condicoesPagamento?: string;
  dadosBancarios?: string;
  observacoes?: string;
  empresaId?: number;
  filialId?: number;
  dataCadastro?: string;
  endereco?: Endereco;
  anonimizado?: boolean;
  lgpdStatus?: string;
  dadosMascarados?: boolean;
}

export interface Produto {
  idProduto?: number;
  descricao: string;
  custo?: number;
  codigoBarras?: string;
  codigoInterno?: string;
  codigoOriginal?: string;
  marca?: string;
  grupo?: string;
  subgrupo?: string;
  modelo?: string;
  imagemUrl?: string;
  imagemMimeType?: string;
  imagemAtualizadaEm?: string;
  enriquecimentoCatalogoStatus?: string;
  unidadeMedida?: UnidadeMedida | string;
  permiteVendaFracionada?: boolean;
  permiteFracionado?: boolean;
  casasDecimaisQuantidade?: number;
  fatorConversao?: number;
  unidadesConversao?: ProdutoUnidadeConversao[];
  embalagem?: string;
  dataAquisicao?: string;
  quantidadeEstoque: number;
  quantidadeReservada?: number;
  estoqueMinimo?: number;
  valorVenda: number;
  margem?: number;
  localizacao?: string;
  pesoBrutoKg?: number | null;
  pesoLiquidoKg?: number | null;
  volumeM3?: number | null;
  alturaCm?: number | null;
  larguraCm?: number | null;
  comprimentoCm?: number | null;
  fragil?: boolean;
  exigeExpedicao?: boolean;
  disponivelAreaVenda?: boolean;
  controlaLote?: boolean;
  controlaSerie?: boolean;
  exigeValidade?: boolean;
  cuidadosEspeciais?: string;
  situacaoFiscal?: string;
  ncm?: string;
  cfop?: string;
  icms?: number;
  ipi?: number;
  pis?: number;
  cofins?: number;
  observacoes?: string;
  empresaId?: number;
  filialId?: number;
  status?: number;
  categoria?: Categoria;
  fornecedor?: Fornecedor;
}

export interface Cliente {
  idCliente?: number;
  nomeRazao: string;
  nomeFantasia?: string;
  telefone?: string;
  celular?: string;
  email?: string;
  tipoDocumento?: number;
  cpfCnpj?: string;
  rgIe?: string;
  situacaoFiscal?: string;
  observacoes?: string;
  empresaId?: number;
  filialId?: number;
  dataCadastro?: string;
  status?: number;
  enderecos?: Endereco[];
  anonimizado?: boolean;
  lgpdStatus?: string;
  dadosMascarados?: boolean;
}
