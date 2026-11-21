import { CrudListDefaults } from '../../core/crud-list-state';
import { ApexRole } from '../../core/models';

export const PRODUCT_VIEW_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN_MASTER',
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE',
  'ROLE_ESTOQUISTA'
];

export const PRODUCT_CREATE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];

export const PRODUCT_EDIT_ROLES: ApexRole[] = [
  ...PRODUCT_CREATE_ROLES,
  'ROLE_SUPERVISOR'
];

export const PRODUCT_PRICE_ROLES: ApexRole[] = PRODUCT_CREATE_ROLES;
export const PRODUCT_DISABLE_ROLES: ApexRole[] = PRODUCT_CREATE_ROLES;

export const PRODUCT_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'descricao',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['categoriaId', 'stockState']
};
