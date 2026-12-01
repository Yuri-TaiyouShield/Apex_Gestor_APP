import { CrudListDefaults } from '../../core/crud-list-state';
import { ApexRole, Despesa } from '../../core/models';
import { ApexBadgeTone } from '../../shared/ui';

export const EXPENSE_VIEW_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN_MASTER',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR'
];

export const EXPENSE_MANAGE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS'
];

export const EXPENSE_SETTLE_ROLES: ApexRole[] = EXPENSE_MANAGE_ROLES;
export const EXPENSE_CANCEL_ROLES: ApexRole[] = EXPENSE_MANAGE_ROLES;

export const EXPENSE_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'dataVencimento',
  sortDir: 'desc',
  pageSize: 20,
  extraKeys: ['tipoDespesaId'],
  allowedStatuses: ['all', 'open', 'overdue', 'paid', 'cancelled']
};

export type ExpenseStateKey = 'open' | 'overdue' | 'paid' | 'cancelled';

export function todayLocalIsoDate(now = new Date()): string {
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function resolveExpenseState(row: Despesa, todayIso = todayLocalIsoDate()): ExpenseStateKey {
  if (row.status === 0) {
    return 'cancelled';
  }
  if (row.dataPagamento && String(row.dataPagamento).trim().length > 0) {
    return 'paid';
  }
  if (row.dataVencimento && row.dataVencimento.slice(0, 10) < todayIso) {
    return 'overdue';
  }
  return 'open';
}

export function expenseStateLabel(state: ExpenseStateKey): string {
  switch (state) {
    case 'paid':
      return 'Paga';
    case 'overdue':
      return 'Vencida';
    case 'cancelled':
      return 'Cancelada';
    default:
      return 'Em aberto';
  }
}

export function expenseStateTone(state: ExpenseStateKey): ApexBadgeTone {
  switch (state) {
    case 'paid':
      return 'success';
    case 'overdue':
      return 'danger';
    case 'cancelled':
      return 'neutral';
    default:
      return 'warning';
  }
}
