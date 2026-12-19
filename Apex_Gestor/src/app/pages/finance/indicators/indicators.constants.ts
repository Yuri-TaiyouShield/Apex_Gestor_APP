import { formatCurrencyBrl } from '../../../core/formatters';

export type IndicatorsTab =
  | 'visao-geral'
  | 'rentabilidade'
  | 'ponto-equilibrio'
  | 'precificacao'
  | 'capital-giro'
  | 'liquidez-balanco'
  | 'investimentos'
  | 'diagnosticos';

export const INDICATORS_EDIT_ROLES: readonly string[] = [
  'ROLE_SYSADMIN',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS'
];

export function confiabilidadeBadgeClass(status: string): string {
  if (status === 'CALCULADO') return 'badge--success';
  if (status === 'SIMULADO_OU_PROJETADO') return 'badge--simulado';
  if (status === 'DADOS_INSUFICIENTES' || status === 'DADOS_DESATUALIZADOS') return 'badge--warning';
  return 'badge--danger';
}

export function rentabilidadeBadgeClass(classif: string): string {
  if (classif === 'ESTRELA_ALTA_CONTRIBUICAO') return 'badge--success';
  if (classif === 'MARGEM_CRITICA_OU_NEGATIVA') return 'badge--danger';
  if (classif === 'BAIXO_VOLUME_E_BAIXA_MARGEM') return 'badge--outline';
  if (classif === 'MARGEM_SAUDAVEL_BAIXO_VOLUME') return 'badge--simulado';
  return 'badge--warning';
}

export function severidadeBadgeClass(sev: string): string {
  if (sev === 'CRITICO') return 'badge--danger';
  if (sev === 'ALERTA') return 'badge--warning';
  return 'badge--success';
}

export function formatIndicatorCurrency(value: number | null | undefined): string {
  return formatCurrencyBrl(value);
}

export function formatIndicatorCurrencyOrNA(value: number | null | undefined): string {
  return value === null || value === undefined ? 'N/D' : formatCurrencyBrl(value);
}

export function formatIndicatorPercent(value: number | null | undefined): string {
  return `${Number(value ?? 0).toFixed(2)}%`;
}

export function formatIndicatorPercentOrNA(value: number | null | undefined): string {
  return value === null || value === undefined ? 'N/D' : formatIndicatorPercent(value);
}

export function formatIndicatorDaysOrNA(value: number | null | undefined): string {
  return value === null || value === undefined ? 'N/D' : `${Number(value).toFixed(1)}d`;
}

export function formatIndicatorIndex(value: number): string {
  return `${Number(value).toFixed(2)}x`;
}

export function formatIndicatorIndexOrNA(value: number | null | undefined): string {
  return value === null || value === undefined ? 'N/D' : formatIndicatorIndex(value);
}

export function formatIndicatorUnitsOrNA(value: number | null | undefined): string {
  return value === null || value === undefined ? 'N/D' : `${Number(value).toFixed(0)} un`;
}

export function formatIndicatorByUnit(value: number, unit: string): string {
  if (unit === 'R$') return formatIndicatorCurrency(value);
  if (unit === '%') return formatIndicatorPercent(value);
  if (unit === 'DIAS') return `${value.toFixed(2)} dias`;
  return `${value.toFixed(2)}`;
}
