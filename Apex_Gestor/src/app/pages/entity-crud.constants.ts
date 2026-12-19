import { CrudListDefaults } from '../core/crud-list-state';
import { ApexRole } from '../core/models';
import { canAssignProfileRole } from './users/users.constants';

export type { EntityRolePolicy } from './tier-b-role-policies';
export { TIER_B_ROLE_POLICIES } from './tier-b-role-policies';

const DEFAULT_SORT_KEYS: Record<string, string> = {
  categories: 'descricao',
  productGroups: 'nome',
  paymentMethods: 'nome',
  expenseTypes: 'nome',
  menus: 'nome',
  profiles: 'nome'
};

export const TIER_B_BASE_PATHS: Record<string, string> = {
  categories: '/categories',
  productGroups: '/product-groups',
  paymentMethods: '/payment-methods',
  expenseTypes: '/expense-types',
  menus: '/menus',
  profiles: '/profiles'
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
