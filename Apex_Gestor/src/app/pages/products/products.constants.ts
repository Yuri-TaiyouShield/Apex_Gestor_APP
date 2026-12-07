import { CrudListDefaults } from '../../core/crud-list-state';
import { PRODUCT_CREATE_ROLES } from '../tier-b-role-policies';

export { PRODUCT_CREATE_ROLES, PRODUCT_EDIT_ROLES, PRODUCT_VIEW_ROLES } from '../tier-b-role-policies';

export const PRODUCT_PRICE_ROLES = PRODUCT_CREATE_ROLES;
export const PRODUCT_DISABLE_ROLES = PRODUCT_CREATE_ROLES;

export const PRODUCT_LIST_DEFAULTS: CrudListDefaults = {
  status: 'all',
  sortKey: 'descricao',
  sortDir: 'asc',
  pageSize: 20,
  extraKeys: ['categoriaId', 'stockState']
};
