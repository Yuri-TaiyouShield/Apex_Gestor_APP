import { Categoria, Cliente, Despesa, Endereco, EntityConfig, Fornecedor, Perfil, Produto, TipoDespesa, Usuario } from './models';

export type EntityRow = Record<string, unknown>;

export interface PayloadBuildOptions {
  isEdit?: boolean;
}

export function toOptionalPositiveInt(value: unknown): number | undefined {
  if (value === null || value === undefined || String(value).trim() === '') {
    return undefined;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed > 0 ? Math.trunc(parsed) : undefined;
}

export function cleanOptionalText(value: unknown): string | undefined {
  if (typeof value !== 'string') {
    return value === undefined || value === null ? undefined : String(value);
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : undefined;
}

export function resolveStatusValue(raw: unknown, fallback = 1): number {
  if (raw === undefined || raw === null || String(raw).trim() === '') {
    return fallback;
  }
  const parsed = Number(raw);
  return Number.isFinite(parsed) ? parsed : fallback;
}

export function normalizeUf(rawUf: unknown, fallbackEstado?: unknown): string | undefined {
  const candidates = [rawUf, fallbackEstado];
  for (const candidate of candidates) {
    if (typeof candidate !== 'string') {
      continue;
    }
    const trimmed = candidate.trim().toUpperCase();
    if (/^[A-Z]{2}$/.test(trimmed)) {
      return trimmed;
    }
  }
  return undefined;
}

export function normalizeCep(raw: unknown): string {
  const trimmed = String(raw ?? '').trim();
  if (!trimmed) {
    return '';
  }
  if (trimmed.includes('***')) {
    return trimmed;
  }
  const digits = trimmed.replace(/\D/g, '');
  if (digits.length === 8 && trimmed.length > 9) {
    return digits;
  }
  return trimmed;
}

export function normalizeEnderecoPayload(
  raw: Partial<Endereco> & EntityRow,
  options: PayloadBuildOptions = {}
): Endereco {
  const normalized: Endereco = {
    cep: normalizeCep(raw['cep']),
    logradouro: cleanOptionalText(raw['logradouro']),
    numero: cleanOptionalText(raw['numero']),
    complemento: cleanOptionalText(raw['complemento']),
    bairro: cleanOptionalText(raw['bairro']),
    cidade: cleanOptionalText(raw['cidade']),
    estado: cleanOptionalText(raw['estado']),
    uf: normalizeUf(raw['uf'], raw['estado'])
  };

  const referencia = cleanOptionalText(raw['referencia']);
  if (referencia !== undefined) normalized.referencia = referencia;
  const instrucoesAcesso = cleanOptionalText(raw['instrucoesAcesso']);
  if (instrucoesAcesso !== undefined) normalized.instrucoesAcesso = instrucoesAcesso;
  const regiaoEntregaId = toOptionalPositiveInt(raw['regiaoEntregaId']);
  if (regiaoEntregaId !== undefined) normalized.regiaoEntregaId = regiaoEntregaId;
  if (raw['padraoEntrega'] !== undefined) normalized.padraoEntrega = Boolean(raw['padraoEntrega']);

  if (options.isEdit) {
    const idEndereco = toOptionalPositiveInt(raw['idEndereco']);
    if (idEndereco !== undefined) {
      normalized.idEndereco = idEndereco;
    }
  }

  return normalized;
}

export function buildClientePayload(
  model: Partial<Cliente> & EntityRow,
  options: PayloadBuildOptions = {}
): Partial<Cliente> {
  const rawEnderecos = Array.isArray(model['enderecos'])
    ? (model['enderecos'] as Array<Partial<Endereco> & EntityRow>)
    : model['endereco'] && typeof model['endereco'] === 'object'
      ? [model['endereco'] as Partial<Endereco> & EntityRow]
      : [];

  const enderecos = rawEnderecos
    .map((item) => normalizeEnderecoPayload(item, options))
    .filter((item, index) => index === 0 || hasAddressContent(item));

  const payload: Partial<Cliente> & EntityRow = {
    nomeRazao: String(model['nomeRazao'] ?? '').trim(),
    nomeFantasia: cleanOptionalText(model['nomeFantasia']),
    tipoDocumento: Number(model['tipoDocumento'] ?? 1) || 1,
    cpfCnpj: cleanOptionalText(model['cpfCnpj']),
    rgIe: cleanOptionalText(model['rgIe']),
    situacaoFiscal: cleanOptionalText(model['situacaoFiscal']),
    telefone: cleanOptionalText(model['telefone']),
    celular: cleanOptionalText(model['celular']),
    email: cleanOptionalText(model['email']),
    status: resolveStatusValue(model['status'], 1),
    dataCadastro: cleanOptionalText(model['dataCadastro']) ?? new Date().toISOString(),
    enderecos
  };

  if (model['observacoes'] !== undefined && model['observacoes'] !== null) {
    payload['observacoes'] = cleanOptionalText(model['observacoes']);
  }

  if (options.isEdit) {
    const idCliente = toOptionalPositiveInt(model['idCliente']);
    if (idCliente !== undefined) {
      payload['idCliente'] = idCliente;
    }
  }

  return payload;
}

export function normalizeEntityPayload(
  config: Pick<EntityConfig, 'key'>,
  model: EntityRow,
  options: PayloadBuildOptions = {}
): EntityRow {
  if (config.key === 'clients') {
    return buildClientePayload(model, options) as EntityRow;
  }

  const clone = structuredClone(model) as EntityRow;
  const payload: EntityRow = {
    ...clone,
    status: resolveStatusValue(clone['status'], 1)
  };

  if (config.key === 'products') {
    payload['quantidadeEstoque'] = Number(payload['quantidadeEstoque'] ?? 0);
    payload['estoqueMinimo'] = Number(payload['estoqueMinimo'] ?? 0);
    payload['valorVenda'] = Number(payload['valorVenda'] ?? 0);
    payload['custo'] = Number(payload['custo'] ?? 0);
    const categoria = asRecord(payload['categoria']);
    const fornecedor = asRecord(payload['fornecedor']);
    if (categoria?.['idCategoria']) {
      categoria['idCategoria'] = Number(categoria['idCategoria']);
    }
    if (fornecedor?.['idFornecedor']) {
      fornecedor['idFornecedor'] = Number(fornecedor['idFornecedor']);
    }
  }

  if (config.key === 'suppliers') {
    payload['dataCadastro'] = payload['dataCadastro'] ?? new Date().toISOString();
  }

  if (config.key === 'users') {
    payload['perfil'] = payload['perfil'] ?? { idPerfil: 1 };
    const perfil = asRecord(payload['perfil']);
    if (perfil?.['idPerfil']) {
      perfil['idPerfil'] = Number(perfil['idPerfil']);
    }
    payload['dataNascimento'] = cleanOptionalText(payload['dataNascimento']) ?? '1990-01-01';
    if (options.isEdit && (!payload['senha'] || String(payload['senha']).trim() === '')) {
      delete payload['senha'];
    }
  }

  if (config.key === 'expenses') {
    delete payload['status'];
    delete payload['dataPagamento'];
    payload['valor'] = Number(payload['valor'] ?? 0);
    const tipoDespesaId = toOptionalPositiveInt(
      payload['tipoDespesaId'] ?? asRecord(payload['tipoDespesa'])?.['idTipoDespesa']
    );
    const planoContaId = toOptionalPositiveInt(payload['planoContaId']);
    const centroCustoId = toOptionalPositiveInt(payload['centroCustoId']);

    if (tipoDespesaId !== undefined) {
      payload['tipoDespesaId'] = tipoDespesaId;
      payload['tipoDespesa'] = { idTipoDespesa: tipoDespesaId };
    } else {
      delete payload['tipoDespesaId'];
      delete payload['tipoDespesa'];
    }
    if (planoContaId !== undefined) {
      payload['planoContaId'] = planoContaId;
    } else {
      delete payload['planoContaId'];
    }
    if (centroCustoId !== undefined) {
      payload['centroCustoId'] = centroCustoId;
    } else {
      delete payload['centroCustoId'];
    }
    for (const dateKey of ['dataVencimento', 'dataCompetencia', 'dataEmissao']) {
      if (!payload[dateKey] || String(payload[dateKey]).trim() === '') {
        delete payload[dateKey];
      }
    }
  }

  if (config.key === 'paymentMethods') {
    payload['tipoPagamento'] = Number(payload['tipoPagamento'] ?? 1);
  }

  if (config.key === 'menus') {
    payload['exibir'] = Number(payload['exibir'] ?? 1);
  }

  return payload;
}

export function formModelFromRow(config: Pick<EntityConfig, 'key'>, row: EntityRow): EntityRow {
  const clone = structuredClone(row) as EntityRow;
  if (config.key === 'clients') {
    const enderecos = clone['enderecos'] as EntityRow[] | undefined;
    clone['endereco'] = enderecos?.[0] ? structuredClone(enderecos[0]) : {};
  }
  if (config.key === 'expenses') {
    const tipo = asRecord(clone['tipoDespesa']);
    if (clone['tipoDespesaId'] == null && tipo?.['idTipoDespesa'] != null) {
      clone['tipoDespesaId'] = tipo['idTipoDespesa'];
    }
  }
  return clone;
}

export function buildFornecedorPayload(
  model: Partial<Fornecedor> & EntityRow,
  options: PayloadBuildOptions = {}
): Partial<Fornecedor> {
  const rawEnd = asRecord(model['endereco']) ?? {};
  const rawCnpj = String(model['cnpj'] ?? '').trim();
  const cnpj = rawCnpj.includes('***') ? rawCnpj : rawCnpj.replace(/\D/g, '') || rawCnpj;

  const payload: Partial<Fornecedor> & EntityRow = {
    razaoSocial: String(model['razaoSocial'] ?? '').trim(),
    nomeFantasia: String(model['nomeFantasia'] ?? '').trim(),
    cnpj,
    inscricaoEstadual: cleanOptionalText(model['inscricaoEstadual']),
    email: cleanOptionalText(model['email']),
    telefone: String(model['telefone'] ?? '').trim(),
    celular: cleanOptionalText(model['celular']),
    situacaoFiscal: cleanOptionalText(model['situacaoFiscal']),
    condicoesPagamento: cleanOptionalText(model['condicoesPagamento']),
    dadosBancarios: cleanOptionalText(model['dadosBancarios']),
    observacoes: cleanOptionalText(model['observacoes']),
    status: resolveStatusValue(model['status'], 1),
    endereco: normalizeEnderecoPayload(rawEnd, options)
  };

  if (options.isEdit) {
    const idFornecedor = toOptionalPositiveInt(model['idFornecedor']);
    if (idFornecedor !== undefined) {
      payload['idFornecedor'] = idFornecedor;
    }
  }
  return payload;
}

export function buildProdutoPayload(
  model: Partial<Produto> & EntityRow,
  options: PayloadBuildOptions = {}
): Partial<Produto> & EntityRow {
  const catId = toOptionalPositiveInt(
    model['categoriaId'] ?? asRecord(model['categoria'])?.['idCategoria']
  );
  const fornId = toOptionalPositiveInt(
    model['fornecedorId'] ?? asRecord(model['fornecedor'])?.['idFornecedor']
  );

  const rawDataAquisicao = cleanOptionalText(model['dataAquisicao']);
  const dataAquisicao = rawDataAquisicao
    ? rawDataAquisicao.includes('T')
      ? rawDataAquisicao
      : `${rawDataAquisicao}T00:00:00`
    : undefined;

  const permiteVendaFracionada = Boolean(model['permiteVendaFracionada'] ?? model['permiteFracionado']);
  const rawQuantidadeEstoque = toNonNegativeNumber(model['quantidadeEstoque'], 0);
  const rawEstoqueMinimo = toNonNegativeNumber(model['estoqueMinimo'], 0);

  const payload: Partial<Produto> & EntityRow = {
    descricao: String(model['descricao'] ?? '').trim(),
    codigoBarras: cleanOptionalText(model['codigoBarras']),
    codigoInterno: cleanOptionalText(model['codigoInterno']),
    codigoOriginal: cleanOptionalText(model['codigoOriginal']),
    marca: cleanOptionalText(model['marca']),
    grupo: cleanOptionalText(model['grupo']),
    subgrupo: cleanOptionalText(model['subgrupo']),
    unidadeMedida: cleanOptionalText(model['unidadeMedida']),
    embalagem: cleanOptionalText(model['embalagem']),
    dataAquisicao,
    localizacao: cleanOptionalText(model['localizacao']),
    situacaoFiscal: cleanOptionalText(model['situacaoFiscal']),
    ncm: cleanOptionalText(model['ncm']),
    cfop: cleanOptionalText(model['cfop']),
    observacoes: cleanOptionalText(model['observacoes']),
    custo: toNonNegativeNumber(model['custo'], 0),
    valorVenda: toNonNegativeNumber(model['valorVenda'], 0),
    margem: toOptionalNumber(model['margem']),
    quantidadeEstoque: permiteVendaFracionada
      ? Number(rawQuantidadeEstoque.toFixed(4))
      : Math.trunc(rawQuantidadeEstoque),
    estoqueMinimo: permiteVendaFracionada
      ? Number(rawEstoqueMinimo.toFixed(4))
      : Math.trunc(rawEstoqueMinimo),
    icms: toOptionalNumber(model['icms']),
    ipi: toOptionalNumber(model['ipi']),
    pis: toOptionalNumber(model['pis']),
    cofins: toOptionalNumber(model['cofins']),
    status: resolveStatusValue(model['status'], 1)
  };

  if (model['permiteVendaFracionada'] !== undefined || model['permiteFracionado'] !== undefined) {
    payload['permiteVendaFracionada'] = permiteVendaFracionada;
  }
  const casasDecimaisQuantidade = toOptionalNumber(model['casasDecimaisQuantidade']);
  if (casasDecimaisQuantidade !== undefined) {
    payload['casasDecimaisQuantidade'] = Math.max(0, Math.trunc(casasDecimaisQuantidade));
  }

  for (const numKey of ['pesoBrutoKg', 'pesoLiquidoKg', 'volumeM3', 'alturaCm', 'larguraCm', 'comprimentoCm'] as const) {
    const val = toOptionalNumber(model[numKey]);
    if (val !== undefined) {
      payload[numKey] = val;
    }
  }
  for (const boolKey of ['fragil', 'exigeExpedicao', 'disponivelAreaVenda', 'controlaLote', 'controlaSerie', 'exigeValidade'] as const) {
    if (model[boolKey] !== undefined) {
      payload[boolKey] = Boolean(model[boolKey]);
    }
  }
  const cuidadosEspeciais = cleanOptionalText(model['cuidadosEspeciais']);
  if (cuidadosEspeciais !== undefined) {
    payload['cuidadosEspeciais'] = cuidadosEspeciais;
  }

  if (catId !== undefined) {
    payload['categoria'] = { idCategoria: catId } as Categoria;
  }
  if (fornId !== undefined) {
    payload['fornecedor'] = { idFornecedor: fornId } as Fornecedor;
  }

  if (options.isEdit) {
    const idProduto = toOptionalPositiveInt(model['idProduto']);
    if (idProduto !== undefined) {
      payload['idProduto'] = idProduto;
    }
  }
  return payload;
}

export function buildUsuarioPayload(
  model: Partial<Usuario> & EntityRow,
  options: PayloadBuildOptions = {}
): Partial<Usuario> & EntityRow {
  const perfilId = toOptionalPositiveInt(
    model['perfilId'] ?? asRecord(model['perfil'])?.['idPerfil']
  );

  const payload: Partial<Usuario> & EntityRow = {
    nome: String(model['nome'] ?? '').trim(),
    login: String(model['login'] ?? '').trim(),
    dataNascimento: cleanOptionalText(model['dataNascimento']) ?? '1990-01-01',
    status: resolveStatusValue(model['status'], 1)
  };
  if (perfilId !== undefined) {
    payload['perfil'] = { idPerfil: perfilId } as Perfil;
  }

  const senha = typeof model['senha'] === 'string' ? model['senha'].trim() : '';
  if (senha) {
    payload['senha'] = senha;
  } else if (!options.isEdit) {
    payload['senha'] = '';
  }

  if (options.isEdit) {
    const idUsuario = toOptionalPositiveInt(model['idUsuario']);
    if (idUsuario !== undefined) {
      payload['idUsuario'] = idUsuario;
    }
  }
  return payload;
}

export function buildDespesaPayload(
  model: Partial<Despesa> & EntityRow
): Partial<Despesa> & EntityRow {
  const tipoDespesaId = toOptionalPositiveInt(
    model['tipoDespesaId'] ?? asRecord(model['tipoDespesa'])?.['idTipoDespesa']
  );
  const planoContaId = toOptionalPositiveInt(model['planoContaId']);
  const centroCustoId = toOptionalPositiveInt(model['centroCustoId']);

  const payload: Partial<Despesa> & EntityRow = {
    descricao: String(model['descricao'] ?? '').trim(),
    valor: toNonNegativeNumber(model['valor'], 0)
  };

  for (const dateKey of ['dataVencimento', 'dataCompetencia', 'dataEmissao'] as const) {
    const cleaned = cleanOptionalText(model[dateKey]);
    if (cleaned) {
      payload[dateKey] = cleaned;
    }
  }
  if (tipoDespesaId !== undefined) {
    payload['tipoDespesaId'] = tipoDespesaId;
    payload['tipoDespesa'] = { idTipoDespesa: tipoDespesaId } as TipoDespesa;
  }
  if (planoContaId !== undefined) {
    payload['planoContaId'] = planoContaId;
  }
  if (centroCustoId !== undefined) {
    payload['centroCustoId'] = centroCustoId;
  }
  return payload;
}

function toNonNegativeNumber(value: unknown, fallback = 0): number {
  if (value === null || value === undefined || String(value).trim() === '') {
    return fallback;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : fallback;
}

function toOptionalNumber(value: unknown): number | undefined {
  if (value === null || value === undefined || String(value).trim() === '') {
    return undefined;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : undefined;
}

function hasAddressContent(endereco: Endereco): boolean {
  return Boolean(
    endereco.cep
    || endereco.logradouro
    || endereco.numero
    || endereco.complemento
    || endereco.bairro
    || endereco.cidade
    || endereco.estado
    || endereco.uf
  );
}

function asRecord(value: unknown): EntityRow | null {
  if (value && typeof value === 'object' && !Array.isArray(value)) {
    return value as EntityRow;
  }
  return null;
}
