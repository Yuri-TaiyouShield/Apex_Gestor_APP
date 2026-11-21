import { CrudListDefaults } from '../core/crud-list-state';
import { ApexRole } from '../core/models';
import { canAssignProfileRole } from './users/users.constants';

const DEFAULT_SORT_KEYS: Record<string, string> = {
  categories: 'descricao',
  productGroups: 'nome',
  paymentMethods: 'nome',
  expenseTypes: 'nome',
  menus: 'nome',
  profiles: 'nome'
};

export interface EntityRolePolicy {
  view: ApexRole[];
  create: ApexRole[];
  edit: ApexRole[];
  disable: ApexRole[];
}

export const TIER_B_BASE_PATHS: Record<string, string> = {
  categories: '/categories',
  productGroups: '/product-groups',
  paymentMethods: '/payment-methods',
  expenseTypes: '/expense-types',
  menus: '/menus',
  profiles: '/profiles'
};

export const TIER_B_ROLE_POLICIES: Record<string, EntityRolePolicy> = {
  categories: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_ADMIN_MASTER', 'ROLE_FINANCEIRO', 'ROLE_AUDITOR', 'ROLE_CONTADOR', 'ROLE_SUPERVISOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR'],
    disable: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR']
  },
  productGroups: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_ADMIN_MASTER', 'ROLE_FINANCEIRO', 'ROLE_AUDITOR', 'ROLE_CONTADOR', 'ROLE_SUPERVISOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR'],
    disable: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR']
  },
  paymentMethods: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_ADMIN_MASTER', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_AUDITOR', 'ROLE_CONTADOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS'],
    disable: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS']
  },
  expenseTypes: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_ADMIN_MASTER', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_AUDITOR', 'ROLE_CONTADOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_CONTADOR'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_CONTADOR'],
    disable: []
  },
  menus: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    disable: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR']
  },
  profiles: {
    view: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    create: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    edit: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR'],
    disable: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE', 'ROLE_GESTOR']
  }
};

export function entityBasePath(key: string): string {
  return TIER_B_BASE_PATHS[key] ?? `/${key}`;
}

export function entityStatusKey(key: string): string {
  return key === 'menus' ? 'exibir' : 'status';
}

export function entityListDefaults(key: string): CrudListDefaults {
  const primarySort = DEFAULT_SORT_KEYS[key] ?? 'id';
  return {
    status: 'all',
    sortKey: primarySort,
    sortDir: 'asc',
    pageSize: 20
  };
}

export function entityRowLabel(row: Record<string, unknown>, fallbackId: unknown): string {
  return String(
    row['nomeRazao'] ??
      row['razaoSocial'] ??
      row['descricao'] ??
      row['nome'] ??
      fallbackId ??
      'Registro'
  );
}

const GLOBAL_CATALOG_KEYS = new Set(['categories', 'productGroups', 'paymentMethods', 'expenseTypes']);

export function isGlobalCatalogRow(key: string, row: Record<string, unknown>): boolean {
  if (!GLOBAL_CATALOG_KEYS.has(key)) {
    return false;
  }
  return Object.prototype.hasOwnProperty.call(row, 'empresaId')
    && (row['empresaId'] === null || row['empresaId'] === undefined);
}

export function isGlobalExpenseType(key: string, row: Record<string, unknown>): boolean {
  return key === 'expenseTypes' && isGlobalCatalogRow(key, row);
}

export function canManageEntityRow(
  key: string,
  row: Record<string, unknown>,
  actorRoles: readonly ApexRole[]
): boolean {
  if (isGlobalCatalogRow(key, row)) {
    return false;
  }
  if (key === 'profiles') {
    const profileName = typeof row['nome'] === 'string' ? row['nome'] : undefined;
    return canAssignProfileRole(profileName, actorRoles);
  }
  return true;
}
