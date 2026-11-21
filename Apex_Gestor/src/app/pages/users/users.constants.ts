import { CrudListDefaults } from '../../core/crud-list-state';
import { ApexRole } from '../../core/models';

export const USER_VIEW_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN_MASTER',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];

export const USER_MANAGE_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN_MASTER'
];

export const USER_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'nome',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['perfilId']
};

export function canonicalProfileName(raw?: string): string {
  if (!raw) return '';
  const ascii = raw
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^A-Za-z0-9]/g, '_')
    .toUpperCase();
  return ascii.startsWith('ROLE_') ? ascii : `ROLE_${ascii}`;
}

export function canAssignProfileRole(
  targetProfileName: string | undefined,
  actorRoles: readonly ApexRole[]
): boolean {
  if (!targetProfileName) return true;
  const canonical = canonicalProfileName(targetProfileName);
  const compact = canonical.replace(/^ROLE_/, '').replace(/_/g, '');
  const hasRole = (role: ApexRole) => actorRoles.includes(role);
  const isSysadmin = hasRole('ROLE_SYSADMIN');
  const isOwnerOrSysadmin = isSysadmin || hasRole('ROLE_DONO') || hasRole('ROLE_DONO_GERENTE');

  if (compact === 'SYSADMIN') {
    return isSysadmin;
  }
  if (compact === 'DONO' || compact === 'DONOGERENTE' || compact === 'ADMINMASTER') {
    return isOwnerOrSysadmin;
  }
  return true;
}
