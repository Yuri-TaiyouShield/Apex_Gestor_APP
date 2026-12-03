export interface NfeXmlDuplicata {
  numero: string;
  vencimento: string;
  valor: number;
}

export interface NfeXmlFornecedorPreview {
  existente: boolean;
  fornecedorId?: number | null;
  cnpj: string;
  razaoSocial: string;
  nomeFantasia?: string;
  inscricaoEstadual?: string;
  telefone?: string;
  cep?: string;
  logradouro?: string;
  numero?: string;
  complemento?: string;
  bairro?: string;
  cidade?: string;
  uf?: string;
}

export interface NfeXmlItemPreview {
  numeroItem: number;
  codigoFornecedor: string;
  descricaoXml: string;
  eanXml?: string;
  eanValido: boolean;
  eanTributavel?: string;
  ncm?: string;
  cfop?: string;
  unidadeComercial?: string;
  quantidadeComercial: number;
  valorUnitarioComercial: number;
  unidadeTributavel?: string;
  quantidadeTributavel?: number;
  valorProdutosItem: number;
  valorDescontoItem: number;
  valorFreteItem: number;
  valorSeguroItem: number;
  valorOutrosItem: number;
  valorIpiItem: number;
  valorIcmsStItem: number;
  custoAquisicaoTotal: number;
  nivelReconhecimento: 'DE_PARA' | 'EAN_GTIN' | 'NOVO_PRODUTO' | string;
  statusConferencia: 'CONFERIDO' | 'PENDENTE_REVISAO' | string;
  mensagemReconhecimento?: string;
  produtoSugeridoId?: number | null;
  produtoSugeridoCodigoInterno?: string;
  produtoSugeridoDescricao?: string;
  produtoSugeridoUnidadeEstoque?: string;
  fatorConversaoSugerido: number;
  quantidadeEstoqueCalculada: number;
  custoUnitarioEfetivoCalculado: number;
  precoVendaSugerido: number;
  candidatosAmbiguosIds?: number[];
}

export interface NfeXmlPreview {
  chaveAcesso: string;
  xmlHashSha256: string;
  numero: string;
  serie: string;
  modelo?: string;
  naturezaOperacao?: string;
  dataEmissao?: string;
  cnpjDestinatario?: string;
  razaoSocialDestinatario?: string;
  filialAtivaCnpj?: string;
  destinatarioCompativel: boolean;
  notaDuplicada: boolean;
  sefazVerificada: boolean;
  avisoSefaz?: string;
  avisos: string[];
  impedimentos: string[];
  fornecedor: NfeXmlFornecedorPreview;
  valorProdutos: number;
  valorFrete: number;
  valorSeguro: number;
  valorDesconto: number;
  outrasDespesas: number;
  valorIpi: number;
  valorIcmsSt: number;
  valorTotal: number;
  totalItens: number;
  itensDePara: number;
  itensEan: number;
  itensNovos: number;
  itensRevisao: number;
  itens: NfeXmlItemPreview[];
  duplicatas: NfeXmlDuplicata[];
  xmlOriginal: string;
}

export interface NfeXmlFornecedorNovo {
  razaoSocial: string;
  nomeFantasia?: string;
  cnpj: string;
  inscricaoEstadual?: string;
  telefone?: string;
  cep?: string;
  logradouro?: string;
  numero?: string;
  complemento?: string;
  bairro?: string;
  cidade?: string;
  uf?: string;
}

export interface NfeXmlItemEfetivacao {
  numeroItem: number;
  codigoFornecedor: string;
  descricaoXml?: string;
  eanXml?: string;
  ncm?: string;
  cfop?: string;
  unidadeComercial?: string;
  quantidadeComercial: number;
  valorUnitarioComercial: number;
  unidadeTributavel?: string;
  quantidadeTributavel?: number;
  valorProdutosItem: number;
  valorDescontoItem?: number;
  valorFreteItem?: number;
  valorSeguroItem?: number;
  valorOutrosItem?: number;
  valorIpiItem?: number;
  valorIcmsStItem?: number;
  acao: 'VINCULAR_EXISTENTE' | 'CRIAR_NOVO';
  produtoId?: number | null;
  fatorConversao: number;
  unidadeEstoque?: string;
  descricaoComercial?: string;
  categoriaId?: number | null;
  precoVenda?: number;
  marca?: string;
  estoqueMinimo?: number;
  nivelReconhecimento?: string;
  confirmarAtualizacaoDePara?: boolean;
}

export interface NfeXmlEfetivacaoRequest {
  chaveAcesso: string;
  xmlOriginal: string;
  numero: string;
  serie: string;
  modelo?: string;
  naturezaOperacao?: string;
  dataEmissao?: string;
  cnpjEmitente: string;
  cnpjDestinatario: string;
  fornecedorId?: number | null;
  fornecedorNovo?: NfeXmlFornecedorNovo;
  valorProdutos?: number;
  valorFrete?: number;
  valorSeguro?: number;
  valorDesconto?: number;
  outrasDespesas?: number;
  valorIpi?: number;
  valorIcmsSt?: number;
  valorTotal?: number;
  gerarContasPagar?: boolean;
  categoriaContaPagarId?: number | null;
  observacoes?: string;
  duplicatas?: NfeXmlDuplicata[];
  itens: NfeXmlItemEfetivacao[];
}

export interface ProdutoFornecedor {
  idProdutoFornecedor: number;
  fornecedorId: number;
  fornecedorNome?: string;
  fornecedorCnpj?: string;
  codigoFornecedor: string;
  produtoId: number;
  produtoCodigoInterno?: string;
  produtoDescricao?: string;
  unidadeCompra?: string;
  unidadeEstoque?: string;
  fatorConversao: number;
  ultimoCusto?: number;
  ultimaCompraEm?: string;
  ativo: boolean;
}

export interface NotaFiscalEntrada {
  idNfEntrada: number;
  numero: string;
  serie: string;
  chaveAcesso?: string;
  cnpjEmitente?: string;
  cnpjDestinatario?: string;
  naturezaOperacao?: string;
  dataEmissao?: string;
  dataEntrada?: string;
  valorTotal: number;
  valorProdutos?: number;
  valorFrete?: number;
  valorSeguro?: number;
  valorDesconto?: number;
  outrasDespesas?: number;
  valorIpi?: number;
  valorIcmsSt?: number;
  fornecedorId?: number;
  fornecedorNome?: string;
  empresaId: number;
  filialId: number;
  statusImportacao?: string;
  sefazVerificada?: boolean;
  usuarioImportacao?: string;
  usuarioEfetivacao?: string;
  itens: Array<{
    idItemNf?: number;
    produtoId: number;
    produtoDescricao: string;
    quantidade: number;
    valorCustoUnitario: number;
    codigoFornecedor?: string;
    unidadeComercial?: string;
    quantidadeComercial?: number;
    fatorConversao?: number;
    quantidadeEstoqueEfetivada?: number;
    custoAquisicaoTotal?: number;
    custoUnitarioEfetivo?: number;
    nivelReconhecimento?: string;
  }>;
}

export type TipoModeloDocumentoFiscal = 'NFE_55' | 'NFCE_65';
export type StatusDocumentoFiscal =
  | 'RASCUNHO'
  | 'ASSINADO'
  | 'AUTORIZADO'
  | 'CONTINGENCIA_OFFLINE'
  | 'REJEITADO'
  | 'CANCELADO'
  | 'INUTILIZADO';
export type AmbienteSefaz = 'HOMOLOGACAO' | 'PRODUCAO';
export type FormaEmissaoFiscal = 'NORMAL' | 'CONTINGENCIA_OFFLINE_NFCE';

export interface DocumentoFiscalEletronico {
  idDocumentoFiscal?: number;
  modelo: TipoModeloDocumentoFiscal;
  serie: number;
  numero: number;
  chaveAcesso?: string;
  protocoloAutorizacao?: string;
  status: StatusDocumentoFiscal;
  ambiente: AmbienteSefaz;
  formaEmissao: FormaEmissaoFiscal;
  vendaId?: number;
  filialId?: number;
  valorTotal: number;
  motivoRejeicao?: string;
  danfeUrl?: string;
  xmlAutorizado?: string;
  emitidoEm?: string;
  autorizadoEm?: string;
}

export interface EmitirNfceRequest {
  vendaId: number;
  cpfCnpjDestinatario?: string;
  nomeDestinatario?: string;
  contingenciaOffline?: boolean;
  justificativaContingencia?: string;
}

export interface CancelarDocumentoFiscalRequest {
  justificativa: string;
}

export interface InutilizarNumeracaoRequest {
  modelo: TipoModeloDocumentoFiscal;
  serie: number;
  numeroInicial: number;
  numeroFinal: number;
  justificativa: string;
}

export interface ConfiguracaoFiscalFilial {
  filialId: number;
  ambiente: AmbienteSefaz;
  regimeTributario: 'SIMPLES_NACIONAL' | 'LUCRO_PRESUMIDO' | 'LUCRO_REAL';
  cscId?: string;
  cscConfigurado?: boolean;
  certificadoA1Validade?: string;
  serieNfcePadrao: number;
  serieNfePadrao: number;
}
