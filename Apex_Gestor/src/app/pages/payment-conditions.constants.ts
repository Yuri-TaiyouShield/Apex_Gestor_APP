import { CrudListDefaults } from '../core/crud-list-state';
import { ApexRole } from '../core/models';

export const PAYMENT_CONDITION_VIEW_ROLES: ApexRole[] = [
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

export const PAYMENT_CONDITION_MANAGE_ROLES: ApexRole[] = [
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

export const PAYMENT_CONDITION_TYPES: Array<{ value: string; label: string }> = [
  { value: 'DINHEIRO', label: 'Dinheiro' },
  { value: 'PIX', label: 'PIX' },
  { value: 'CARTAO', label: 'Cartão' },
  { value: 'BOLETO', label: 'Boleto' },
  { value: 'CHEQUE', label: 'Cheque' },
  { value: 'TRANSFERENCIA', label: 'Transferência' }
];

export const PAYMENT_CONDITION_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'nome',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['tipo']
};
