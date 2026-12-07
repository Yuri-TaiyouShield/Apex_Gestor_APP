import { CrudListDefaults } from '../../core/crud-list-state';

export { SUPPLIER_VIEW_ROLES, SUPPLIER_WRITE_ROLES } from '../tier-b-role-policies';

export const SUPPLIER_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'razaoSocial',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['uf']
};
