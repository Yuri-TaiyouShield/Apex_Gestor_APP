import {
  ApexRole,
  ClassificacaoCusto,
  GrupoDreGerencial,
  NaturezaContaGerencial,
  OrigemClassificacaoFinanceira,
  PlanoContasResponse,
  TipoCentroCusto,
  TipoContaGerencial
} from '../../../core/models';

export type FoundationTab = 'plano-contas' | 'centros-custo' | 'classificacao' | 'competencia';
export type PlanoViewMode = 'grouped' | 'tree';

export interface FlattenedAccountNode {
  account: PlanoContasResponse;
  depth: number;
}

export interface PlanoGroupBlock {
  grupo: string;
  label: string;
  accounts: PlanoContasResponse[];
}

export interface PendingDraft {
  planoContaId: number | null;
  centroCustoId: number | null;
  motivo: string;
}

export const FOUNDATION_MUTATION_ROLES: readonly ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO_GERENTE',
  'ROLE_DONO',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_CONTADOR',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO'
];

export const TIPO_CONTA_OPTIONS: Array<{ value: TipoContaGerencial; label: string }> = [
  { value: 'RECEITA', label: 'Receita' },
  { value: 'DEDUCAO', label: 'Dedução' },
  { value: 'CMV', label: 'CMV' },
  { value: 'DESPESA', label: 'Despesa' },
  { value: 'FINANCEIRO', label: 'Financeiro' },
  { value: 'OUTRAS', label: 'Outras' },
  { value: 'TRIBUTO_LUCRO', label: 'Tributo sobre Lucro' },
  { value: 'INVESTIMENTO', label: 'Investimento' }
];

export const NATUREZA_OPTIONS: Array<{ value: NaturezaContaGerencial; label: string }> = [
  { value: 'CREDITO', label: 'Crédito' },
  { value: 'DEBITO', label: 'Débito' }
];

export const CLASSIFICACAO_CUSTO_OPTIONS: Array<{ value: ClassificacaoCusto; label: string }> = [
  { value: 'FIXO', label: 'Fixo' },
  { value: 'VARIAVEL', label: 'Variável' },
  { value: 'NAO_APLICAVEL', label: 'Não aplicável' }
];

export const GRUPO_DRE_OPTIONS: Array<{ value: GrupoDreGerencial; label: string }> = [
  { value: 'RECEITA_BRUTA', label: 'Receita Bruta' },
  { value: 'DEVOLUCOES_CANCELAMENTOS', label: 'Devoluções e Cancelamentos' },
  { value: 'DESCONTOS_CONCEDIDOS', label: 'Descontos Concedidos' },
  { value: 'TRIBUTOS_SOBRE_VENDAS', label: 'Tributos sobre Vendas' },
  { value: 'CMV', label: 'CMV' },
  { value: 'DESPESA_COMERCIAL', label: 'Despesa Comercial' },
  { value: 'DESPESA_ADMINISTRATIVA', label: 'Despesa Administrativa' },
  { value: 'DESPESA_OPERACIONAL', label: 'Despesa Operacional' },
  { value: 'DESPESA_PESSOAL', label: 'Despesa de Pessoal' },
  { value: 'DESPESA_INFRAESTRUTURA', label: 'Despesa de Infraestrutura' },
  { value: 'DESPESA_FINANCEIRA', label: 'Despesa Financeira' },
  { value: 'RECEITA_FINANCEIRA', label: 'Receita Financeira' },
  { value: 'OUTRAS_RECEITAS', label: 'Outras Receitas' },
  { value: 'OUTRAS_DESPESAS', label: 'Outras Despesas' },
  { value: 'TRIBUTOS_SOBRE_LUCRO', label: 'Tributos sobre Lucro' },
  { value: 'NAO_APLICAVEL_DRE', label: 'Não Aplicável ao DRE' }
];

export const TIPO_CENTRO_CUSTO_OPTIONS: Array<{ value: TipoCentroCusto; label: string }> = [
  { value: 'LOJA', label: 'Loja' },
  { value: 'ADMINISTRATIVO', label: 'Administrativo' },
  { value: 'COMERCIAL', label: 'Comercial' },
  { value: 'LOGISTICA', label: 'Logística' },
  { value: 'EXPANSAO', label: 'Expansão' },
  { value: 'GERAL', label: 'Geral' }
];

export const ORIGEM_CLASSIFICACAO_OPTIONS: Array<{ value: OrigemClassificacaoFinanceira; label: string }> = [
  { value: 'DESPESA', label: 'Despesa' },
  { value: 'CONTA_PAGAR', label: 'Conta a Pagar' },
  { value: 'CONTA_RECEBER', label: 'Conta a Receber' },
  { value: 'VENDA', label: 'Venda' },
  { value: 'DEVOLUCAO', label: 'Devolução' },
  { value: 'NFE_ENTRADA', label: 'NF-e Entrada' },
  { value: 'CAIXA_MOVIMENTACAO', label: 'Movimentação de Caixa' }
];

const GRUPO_DRE_LABELS: Record<string, string> = Object.fromEntries(
  GRUPO_DRE_OPTIONS.map((item) => [item.value, item.label])
);

const ORIGEM_LABELS: Record<string, string> = Object.fromEntries(
  ORIGEM_CLASSIFICACAO_OPTIONS.map((item) => [item.value, item.label])
);

export function grupoDreLabel(grupo: string): string {
  return GRUPO_DRE_LABELS[grupo] ?? grupo;
}

export function origemLabel(origem: string): string {
  return ORIGEM_LABELS[origem] ?? origem;
}

export function currentYearMonth(): string {
  return new Date().toISOString().slice(0, 7);
}
