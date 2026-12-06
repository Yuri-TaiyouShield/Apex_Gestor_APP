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

export type AmbienteFiscal = 'PRODUCAO' | 'HOMOLOGACAO';
export type ProvedorFiscalTipo =
  | 'SEFAZ_NATIVO'
  | 'FOCUS_NFE'
  | 'NUVEM_FISCAL'
  | 'TECNOSPEED'
  | 'HOMOLOGACAO_SIMULADA';
export type ModeloDocumentoFiscal = '55' | '65' | 'NFE' | 'NFCE';
export type StatusNotaFiscal =
  | 'RASCUNHO'
  | 'ASSINADA'
  | 'TRANSMITIDA'
  | 'AUTORIZADA'
  | 'REJEITADA'
  | 'CONTINGENCIA'
  | 'CANCELADA'
  | 'DENEGADA';
export type StatusContingenciaOutbox =
  | 'PENDENTE'
  | 'PROCESSANDO'
  | 'TRANSMITIDA'
  | 'FALHA_PERMANENTE';
export type StatusCertificadoFiscal = 'ATIVO' | 'EXPIRANDO' | 'EXPIRADO' | 'REVOGADO';

export interface ConfiguracaoFiscalRequest {
  crt?: number;
  inscricaoMunicipal?: string;
  cnae?: string;
  uf?: string;
  codigoMunicipioIbge?: string;
  cep?: string;
  logradouro?: string;
  numero?: string;
  complemento?: string;
  bairro?: string;
  cidade?: string;
  ambienteFiscal?: AmbienteFiscal;
  serieNfe?: number;
  proximoNumeroNfe?: number;
  serieNfce?: number;
  proximoNumeroNfce?: number;
  cscId?: string;
  cscTokenPlaintext?: string;
  qrcodeVersao?: string;
  provedorFiscal?: ProvedorFiscalTipo;
  provedorEndpoint?: string;
  provedorTokenPlaintext?: string;
  habilitarReformaTributaria?: boolean;
  contadorNome?: string;
  contadorCpf?: string;
  contadorCrc?: string;
  contadorCnpj?: string;
  contadorEmail?: string;
}

export interface ConfiguracaoFiscalResponse {
  idConfigFiscal: number;
  empresaId: number;
  filialId: number;
  crt: number;
  inscricaoMunicipal?: string | null;
  cnae?: string | null;
  uf?: string | null;
  codigoMunicipioIbge?: string | null;
  cep?: string | null;
  logradouro?: string | null;
  numero?: string | null;
  complemento?: string | null;
  bairro?: string | null;
  cidade?: string | null;
  ambienteFiscal: AmbienteFiscal;
  serieNfe: number;
  proximoNumeroNfe: number;
  serieNfce: number;
  proximoNumeroNfce: number;
  cscId?: string | null;
  cscTokenConfigurado: boolean;
  qrcodeVersao?: string | null;
  provedorFiscal: ProvedorFiscalTipo;
  provedorEndpoint?: string | null;
  provedorTokenConfigurado: boolean;
  modoContingencia?: string | null;
  contingenciaAtiva: boolean;
  contingenciaMotivo?: string | null;
  contingenciaInicio?: string | null;
  habilitarReformaTributaria: boolean;
  contadorNome?: string | null;
  contadorCrc?: string | null;
  contadorEmail?: string | null;
}

export interface CertificadoResumo {
  idCertificado: number;
  empresaId: number;
  filialId: number;
  tipo: string;
  aliasCertificado?: string | null;
  cnpjTitular?: string | null;
  razaoSocialTitular?: string | null;
  numeroSerie?: string | null;
  emissorDn?: string | null;
  validoDe?: string | null;
  validoAte?: string | null;
  sha256Fingerprint?: string | null;
  ativo: boolean;
  status: StatusCertificadoFiscal;
  diasParaVencer: number;
  a3NotaTecnica?: string | null;
}

export interface RegraTributariaRequest {
  nome: string;
  regimeTributario: number;
  tipoOperacao: string;
  ufOrigem?: string;
  ufDestino?: string;
  ncmPrefixo?: string;
  cest?: string;
  cfop: string;
  cstIcms?: string;
  csosn?: string;
  aliqIcms?: number;
  reducaoBcIcms?: number;
  aliqFcp?: number;
  mvaSt?: number;
  aliqIcmsSt?: number;
  cstIpi?: string;
  aliqIpi?: number;
  cstPis?: string;
  aliqPis?: number;
  cstCofins?: string;
  aliqCofins?: number;
  cBenef?: string;
  cClassTrib?: string;
  cstIbsCbs?: string;
  aliqIbsUf?: number;
  aliqIbsMun?: number;
  aliqCbs?: number;
  aliqIs?: number;
  vigenciaInicio: string;
  vigenciaFim?: string;
  prioridade?: number;
  ativo?: boolean;
}

export interface RegraTributariaFiscal {
  idRegraTributaria: number;
  empresaId: number;
  filialId: number;
  nome: string;
  regimeTributario: number;
  tipoOperacao: string;
  ufOrigem?: string | null;
  ufDestino?: string | null;
  ncmPrefixo?: string | null;
  cest?: string | null;
  cfop: string;
  cstIcms?: string | null;
  csosn?: string | null;
  aliqIcms: number;
  reducaoBcIcms: number;
  aliqFcp: number;
  mvaSt: number;
  aliqIcmsSt: number;
  cstIpi?: string | null;
  aliqIpi: number;
  cstPis?: string | null;
  aliqPis: number;
  cstCofins?: string | null;
  aliqCofins: number;
  cBenef?: string | null;
  cClassTrib?: string | null;
  cstIbsCbs?: string | null;
  aliqIbsUf: number;
  aliqIbsMun: number;
  aliqCbs: number;
  aliqIs: number;
  vigenciaInicio: string;
  vigenciaFim?: string | null;
  prioridade: number;
  ativo: boolean;
  criadoEm?: string;
  atualizadoEm?: string;
}

export interface ProdutoFiscalPerfilRequest {
  produtoId: number;
  cest?: string;
  origemMercadoria?: number;
  cstIcms?: string;
  csosn?: string;
  cstIpi?: string;
  cstPis?: string;
  cstCofins?: string;
  cBenef?: string;
  exTipi?: string;
  gtinTributavel?: string;
  unidadeTributavel?: string;
  fatorTributavel?: number;
  cClassTrib?: string;
  cstIbsCbs?: string;
  sujeitoImpostoSeletivo?: boolean;
}

export interface ProdutoFiscalPerfil {
  idProdutoFiscal: number;
  empresaId: number;
  filialId: number;
  produtoId: number;
  cest?: string | null;
  origemMercadoria: number;
  cstIcms?: string | null;
  csosn?: string | null;
  cstIpi?: string | null;
  cstPis?: string | null;
  cstCofins?: string | null;
  cBenef?: string | null;
  exTipi?: string | null;
  gtinTributavel?: string | null;
  unidadeTributavel?: string | null;
  fatorTributavel: number;
  cClassTrib?: string | null;
  cstIbsCbs?: string | null;
  sujeitoImpostoSeletivo: boolean;
  atualizadoEm?: string;
}

export interface IbptImportacaoResponse {
  uf: string;
  versao: string;
  registrosImportados: number;
}

export interface ItemEmissaoRequest {
  produtoId?: number | null;
  codigoProduto?: string;
  gtin?: string;
  descricao: string;
  ncm: string;
  cest?: string;
  cfop?: string;
  origemMercadoria?: number;
  unidade: string;
  quantidade: number;
  valorUnitario: number;
  valorDesconto?: number;
  valorFrete?: number;
  valorSeguro?: number;
  valorOutros?: number;
}

export interface PagamentoEmissaoRequest {
  meioPagamentoSefaz: string;
  valorPago: number;
  valorTroco?: number;
}

export interface DestinatarioRequest {
  clienteId?: number | null;
  cpfCnpj?: string;
  nomeRazao?: string;
  indIeDest?: number;
  inscricaoEstadual?: string;
  email?: string;
  uf?: string;
  codigoMunicipioIbge?: string;
  cidade?: string;
  logradouro?: string;
  numero?: string;
  bairro?: string;
  cep?: string;
}

export interface EmitirNotaFiscalRequest {
  vendaId?: number | null;
  modelo: ModeloDocumentoFiscal;
  finalidade?: number;
  naturezaOperacao?: string;
  tipoEmissao?: string;
  justificativaContingencia?: string;
  informacoesComplementares?: string;
  idempotencyKey?: string;
  destinatario?: DestinatarioRequest;
  itens?: ItemEmissaoRequest[];
  pagamentos?: PagamentoEmissaoRequest[];
}

export interface NotaFiscalItemResponse {
  idItemNfSaida: number;
  numeroItem: number;
  produtoId?: number | null;
  codigoProduto?: string | null;
  descricao: string;
  ncm?: string | null;
  cfop?: string | null;
  unidadeComercial?: string | null;
  quantidadeComercial: number;
  valorUnitarioComercial: number;
  valorBruto: number;
  valorDesconto: number;
  cstIcms?: string | null;
  csosn?: string | null;
  valorIcms: number;
  valorIcmsSt: number;
  valorIpi: number;
  valorPis: number;
  valorCofins: number;
  cClassTrib?: string | null;
  cstIbsCbs?: string | null;
  valorIbsUf: number;
  valorIbsMun: number;
  valorCbs: number;
  valorIs: number;
  valorTributosAproxIbpt: number;
}

export interface NotaFiscalEventoResponse {
  idEventoNf: number;
  tipoEvento: string;
  sequenciaEvento: number;
  justificativaOuCorrecao?: string | null;
  statusSefaz?: string | null;
  codigoStatusSefaz?: string | null;
  motivoSefaz?: string | null;
  numeroProtocolo?: string | null;
  criadoEm?: string | null;
}

export interface NotaFiscalResponse {
  idNfSaida: number;
  empresaId: number;
  filialId: number;
  vendaId?: number | null;
  clienteId?: number | null;
  modelo: string;
  serie: number;
  numero: number;
  chaveAcesso?: string | null;
  ambiente: number;
  tipoEmissao: number;
  finalidade: number;
  naturezaOperacao?: string | null;
  dataEmissao?: string | null;
  statusSefaz: StatusNotaFiscal;
  codigoStatusSefaz?: string | null;
  motivoSefaz?: string | null;
  numeroProtocolo?: string | null;
  protocoloAutorizadoEm?: string | null;
  qrcodeUrl?: string | null;
  qrcodeVersao?: string | null;
  urlConsultaChave?: string | null;
  valorProdutos: number;
  valorDesconto: number;
  valorIcms: number;
  valorIcmsSt: number;
  valorIpi: number;
  valorPis: number;
  valorCofins: number;
  valorIbsUf: number;
  valorIbsMun: number;
  valorCbs: number;
  valorIs: number;
  valorTributosAproxIbpt: number;
  valorTotal: number;
  provedorFiscal?: string | null;
  itens: NotaFiscalItemResponse[];
}

export interface EventoCancelamentoRequest {
  justificativa: string;
}

export interface EventoCartaCorrecaoRequest {
  correcao: string;
}

export interface InutilizarNumeracaoRequest {
  modelo: ModeloDocumentoFiscal;
  serie: number;
  numeroInicial: number;
  numeroFinal: number;
  justificativa: string;
}

export interface NotaFiscalInutilizacao {
  idInutilizacao: number;
  empresaId: number;
  filialId: number;
  modelo: string;
  serie: number;
  ano: number;
  numeroInicial: number;
  numeroFinal: number;
  ambiente: number;
  justificativa: string;
  statusSefaz: string;
  codigoStatusSefaz?: string | null;
  motivoSefaz?: string | null;
  numeroProtocolo?: string | null;
  criadoPor?: string;
  criadoEm?: string;
}

export interface AtivarContingenciaRequest {
  tipoContingencia: string;
  motivo: string;
}

export interface AtivarContingenciaResponse {
  contingenciaAtiva: boolean;
  modoContingencia: string;
}

export interface DesativarContingenciaResponse {
  contingenciaAtiva: boolean;
}

export interface ContingenciaOutboxResponse {
  idContingenciaOutbox: number;
  nfSaidaId: number;
  chaveAcesso?: string | null;
  modelo: string;
  numero: number;
  serie: number;
  tipoContingencia: string;
  status: StatusContingenciaOutbox;
  prazoLegalAte?: string | null;
  alertaPrazoEmitido: boolean;
  tentativas: number;
  proximaTentativaEm?: string | null;
  ultimoErro?: string | null;
  transmitidoEm?: string | null;
}

export interface StatusServicoResponse {
  disponivel: boolean;
  codigoStatusSefaz?: string | null;
  motivoSefaz?: string | null;
  autorizador?: string | null;
  requerCertificadoA1Real: boolean;
}

export interface AlertaValidacaoContabil {
  severidade: string;
  codigo: string;
  documentoReferencia?: string | null;
  mensagem: string;
}

export interface RelatorioValidacaoContabil {
  competencia: string;
  aptoParaEntrega: boolean;
  totalDocumentos: number;
  totalAlertas: number;
  alertas: AlertaValidacaoContabil[];
}

export interface ExportacaoContabilLote {
  idExportacao: number;
  empresaId: number;
  filialId: number;
  tipoExportacao: string;
  competenciaAnoMes: string;
  status: string;
  totalDocumentos: number;
  totalAlertasValidacao: number;
  relatorioValidacaoJson?: string | null;
  arquivoSha256?: string | null;
  geradoPor: string;
  geradoEm: string;
}
