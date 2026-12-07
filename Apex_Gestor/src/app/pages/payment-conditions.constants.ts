import { CrudListDefaults } from '../core/crud-list-state';

export { PAYMENT_CONDITION_MANAGE_ROLES, PAYMENT_CONDITION_VIEW_ROLES } from './tier-b-role-policies';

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
