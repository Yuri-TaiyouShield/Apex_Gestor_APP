import { Cliente, Endereco, EntityConfig } from './models';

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
    observacoes: cleanOptionalText(model['observacoes']),
    status: resolveStatusValue(model['status'], 1),
    dataCadastro: cleanOptionalText(model['dataCadastro']) ?? new Date().toISOString(),
    enderecos
  };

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
