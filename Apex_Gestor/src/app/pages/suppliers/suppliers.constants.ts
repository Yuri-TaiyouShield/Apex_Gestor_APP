import { CrudListDefaults } from '../../core/crud-list-state';
import { ApexRole } from '../../core/models';

export const SUPPLIER_VIEW_ROLES: ApexRole[] = [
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
  'ROLE_CONTADOR',
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE'
];

export const SUPPLIER_WRITE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];

export const SUPPLIER_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'razaoSocial',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['uf']
};
