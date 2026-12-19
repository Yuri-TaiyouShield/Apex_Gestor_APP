import { ApexRole } from '../../core/models';
import { StatusOrcamentoComercial } from '../../core/models/commercial.models';
import { ApexBadgeTone } from '../../shared/ui';

export const QUOTE_VIEW_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_SUPERVISOR',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_CAIXA',
  'ROLE_VENDEDOR'
];

export const QUOTE_WRITE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_SUPERVISOR',
  'ROLE_CAIXA',
  'ROLE_VENDEDOR'
];

export const QUOTE_APPROVE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_SUPERVISOR'
];

export const QUOTE_STATUS_OPTIONS: ReadonlyArray<{ value: StatusOrcamentoComercial | ''; label: string }> = [
  { value: '', label: 'Todos os status' },
  { value: 'RASCUNHO', label: 'Rascunho' },
  { value: 'ENVIADO', label: 'Enviado' },
  { value: 'APROVADO', label: 'Aprovado' },
  { value: 'RECUSADO', label: 'Recusado' },
  { value: 'CONVERTIDO', label: 'Convertido em venda' },
  { value: 'EXPIRADO', label: 'Expirado' },
  { value: 'CANCELADO', label: 'Cancelado' }
];

const STATUS_META: Record<StatusOrcamentoComercial, { label: string; tone: ApexBadgeTone }> = {
  RASCUNHO: { label: 'Rascunho', tone: 'neutral' },
  ABERTO: { label: 'Aberto', tone: 'info' },
  ENVIADO: { label: 'Enviado', tone: 'info' },
  APROVADO: { label: 'Aprovado', tone: 'success' },
  RECUSADO: { label: 'Recusado', tone: 'warning' },
  CONVERTIDO: { label: 'Convertido em venda', tone: 'success' },
  EXPIRADO: { label: 'Expirado', tone: 'warning' },
  CANCELADO: { label: 'Cancelado', tone: 'danger' }
};

export function quoteStatusLabel(status: StatusOrcamentoComercial): string {
  return STATUS_META[status]?.label ?? status;
}

export function quoteStatusTone(status: StatusOrcamentoComercial): ApexBadgeTone {
  return STATUS_META[status]?.tone ?? 'neutral';
}

export function isQuoteEditable(status: StatusOrcamentoComercial): boolean {
  return status === 'RASCUNHO' || status === 'ABERTO' || status === 'ENVIADO';
}

export function isQuoteConvertible(status: StatusOrcamentoComercial): boolean {
  return status === 'RASCUNHO' || status === 'ABERTO' || status === 'ENVIADO' || status === 'APROVADO';
}

export function isQuoteCancelable(status: StatusOrcamentoComercial): boolean {
  return status !== 'CONVERTIDO' && status !== 'CANCELADO';
}
