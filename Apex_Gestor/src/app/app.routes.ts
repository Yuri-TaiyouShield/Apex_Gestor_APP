import { Routes } from '@angular/router';

import { featureGuard, requireAuthGuard, roleGuard } from './core/auth.guard';
import {
  EXPENSE_MANAGE_ROLES,
  EXPENSE_VIEW_ROLES,
  PAYMENT_CONDITION_MANAGE_ROLES,
  PAYMENT_CONDITION_VIEW_ROLES,
  PRODUCT_CREATE_ROLES,
  PRODUCT_EDIT_ROLES,
  PRODUCT_VIEW_ROLES,
  SUPPLIER_VIEW_ROLES,
  SUPPLIER_WRITE_ROLES,
  TIER_B_ROLE_POLICIES,
  USER_MANAGE_ROLES,
  USER_VIEW_ROLES
} from './pages/tier-b-role-policies';
import { ApexFeatureKey } from './core/feature-menu.config';
import { LOGISTICS_ROUTES } from './pages/logistics/logistics.routes';

const MANAGER_ROLES = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const ADMIN_MANAGEMENT_ROLES = [...MANAGER_ROLES, 'ROLE_ADMIN_MASTER', 'ROLE_ADMINISTRACAO'];
const FINANCE_ROLES = [...MANAGER_ROLES, 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_AUDITOR', 'ROLE_CONTADOR'];
const FINANCE_COMPLIANCE_ROLES = [...FINANCE_ROLES, 'ROLE_ADVOGADO'];
const FINANCE_FOUNDATION_ROLES = [
  ...ADMIN_MANAGEMENT_ROLES,
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_GESTOR'
];
const STAFF_DASHBOARD_ROLES = [
  ...FINANCE_FOUNDATION_ROLES,
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_DESPACHANTE',
  'ROLE_ESTOQUISTA',
  'ROLE_MOTORISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE',
  'ROLE_ADVOGADO',
  'ROLE_SUPERVISOR'
];
const CASHIER_ROLES = [...MANAGER_ROLES, 'ROLE_CAIXA'];
const SALES_ROLES = [...CASHIER_ROLES, 'ROLE_VENDEDOR'];
const CLIENT_EDIT_ROLES = [...MANAGER_ROLES, 'ROLE_ADMINISTRACAO', 'ROLE_GESTOR', 'ROLE_SUPERVISOR'];
const CLIENT_VIEW_ROLES = [...SALES_ROLES, 'ROLE_ADMINISTRACAO', 'ROLE_GESTOR', 'ROLE_SUPERVISOR', 'ROLE_AUDITOR', 'ROLE_CONTADOR'];
const INVOICE_ENTRY_ROLES = [...ADMIN_MANAGEMENT_ROLES, 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_DESPACHANTE', 'ROLE_ESTOQUISTA', 'ROLE_SUPERVISOR', 'ROLE_GESTOR'];

const loadEntityList = () => import('./pages/entity-list.page').then((m) => m.EntityListPage);
const loadEntityForm = () => import('./pages/entity-form.page').then((m) => m.EntityFormPage);
const loadEntityDetail = () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage);

function tierBRoutes(
  path: string,
  entity: string,
  titles: readonly [string, string, string, string],
  features?: ApexFeatureKey[]
): Routes {
  const policy = TIER_B_ROLE_POLICIES[entity];
  const guards = features?.length ? [roleGuard, featureGuard] : [roleGuard];
  const extra = features?.length ? { features } : {};
  return [
    { path, title: titles[0], canActivate: guards, data: { entity, reuseOnQueryParams: true, roles: policy.view, ...extra }, loadComponent: loadEntityList },
    { path: `${path}/new`, title: titles[1], canActivate: guards, data: { entity, mode: 'create', roles: policy.create, ...extra }, loadComponent: loadEntityForm },
    { path: `${path}/:id/edit`, title: titles[2], canActivate: guards, data: { entity, mode: 'edit', roles: policy.edit, ...extra }, loadComponent: loadEntityForm },
    { path: `${path}/:id`, title: titles[3], canActivate: guards, data: { entity, mode: 'detail', roles: policy.view, ...extra }, loadComponent: loadEntityDetail }
  ];
}

function crudRoutes(
  path: string,
  entity: string,
  titles: readonly [string, string, string, string],
  roles: readonly [readonly string[], readonly string[], readonly string[]],
  loaders: readonly [NonNullable<Routes[number]['loadComponent']>, NonNullable<Routes[number]['loadComponent']>, NonNullable<Routes[number]['loadComponent']>],
  features?: ApexFeatureKey[]
): Routes {
  const guards = features?.length ? [roleGuard, featureGuard] : [roleGuard];
  const extra = features?.length ? { features } : {};
  return [
    { path, title: titles[0], canActivate: guards, data: { entity, reuseOnQueryParams: true, roles: roles[0], ...extra }, loadComponent: loaders[0] },
    { path: `${path}/new`, title: titles[1], canActivate: guards, data: { mode: 'create', roles: roles[1], ...extra }, loadComponent: loaders[1] },
    { path: `${path}/:id/edit`, title: titles[2], canActivate: guards, data: { mode: 'edit', roles: roles[2], ...extra }, loadComponent: loaders[1] },
    { path: `${path}/:id`, title: titles[3], canActivate: guards, data: { mode: 'detail', roles: roles[0], ...extra }, loadComponent: loaders[2] }
  ];
}

function financeRoute(
  path: string,
  title: string,
  roles: readonly string[],
  loadComponent: NonNullable<Routes[number]['loadComponent']>,
  features: ApexFeatureKey[] = ['FINANCIAL_CORE']
): Routes[number] {
  return { path, title, canActivate: [roleGuard, featureGuard], data: { roles, features }, loadComponent };
}

export const routes: Routes = [
  {
    path: '',
    title: 'Dashboard',
    canActivate: [roleGuard],
    data: { roles: STAFF_DASHBOARD_ROLES },
    loadComponent: () => import('./pages/dashboard.page').then((m) => m.DashboardPage)
  },
  {
    path: 'store',
    title: 'Loja online',
    loadComponent: () => import('./pages/storefront.page').then((m) => m.StorefrontPage)
  },
  {
    path: 'cart',
    title: 'Carrinho',
    loadComponent: () => import('./pages/cart.page').then((m) => m.CartPage)
  },
  {
    path: 'checkout',
    title: 'Checkout',
    canActivate: [requireAuthGuard],
    loadComponent: () => import('./pages/checkout.page').then((m) => m.CheckoutPage)
  },
  {
    path: 'login',
    title: 'Acesso',
    loadComponent: () => import('./pages/login.page').then((m) => m.LoginPage)
  },
  ...crudRoutes(
    'products',
    'products',
    ['Produtos', 'Novo produto', 'Editar produto', 'Detalhes do produto'],
    [PRODUCT_VIEW_ROLES, PRODUCT_CREATE_ROLES, PRODUCT_EDIT_ROLES],
    [
      () => import('./pages/products/products-list.page').then((m) => m.ProductsListPage),
      () => import('./pages/products/product-form.page').then((m) => m.ProductFormPage),
      () => import('./pages/products/product-detail.page').then((m) => m.ProductDetailPage)
    ]
  ),
  ...crudRoutes(
    'clients',
    'clients',
    ['Clientes', 'Novo cliente', 'Editar cliente', 'Detalhes do cliente'],
    [CLIENT_VIEW_ROLES, [...CLIENT_EDIT_ROLES, 'ROLE_VENDEDOR'], CLIENT_EDIT_ROLES],
    [
      () => import('./pages/clients/clients-list.page').then((m) => m.ClientsListPage),
      () => import('./pages/clients/client-form.page').then((m) => m.ClientFormPage),
      () => import('./pages/clients/client-detail.page').then((m) => m.ClientDetailPage)
    ]
  ),
  ...crudRoutes(
    'suppliers',
    'suppliers',
    ['Fornecedores', 'Novo fornecedor', 'Editar fornecedor', 'Detalhes do fornecedor'],
    [SUPPLIER_VIEW_ROLES, SUPPLIER_WRITE_ROLES, SUPPLIER_WRITE_ROLES],
    [
      () => import('./pages/suppliers/suppliers-list.page').then((m) => m.SuppliersListPage),
      () => import('./pages/suppliers/supplier-form.page').then((m) => m.SupplierFormPage),
      () => import('./pages/suppliers/supplier-detail.page').then((m) => m.SupplierDetailPage)
    ]
  ),
  ...crudRoutes(
    'users',
    'users',
    ['Funcionários e Usuários', 'Novo funcionário', 'Editar funcionário', 'Detalhes do funcionário'],
    [USER_VIEW_ROLES, USER_MANAGE_ROLES, USER_MANAGE_ROLES],
    [
      () => import('./pages/users/users-list.page').then((m) => m.UsersListPage),
      () => import('./pages/users/user-form.page').then((m) => m.UserFormPage),
      () => import('./pages/users/user-detail.page').then((m) => m.UserDetailPage)
    ]
  ),
  {
    path: 'pos',
    title: 'PDV',
    canActivate: [roleGuard],
    data: { roles: SALES_ROLES },
    loadComponent: () => import('./pages/point-of-sale.page').then((m) => m.PointOfSalePage)
  },
  {
    path: 'cashier',
    title: 'Caixa',
    canActivate: [roleGuard],
    data: { roles: CASHIER_ROLES },
    loadComponent: () => import('./pages/cashier.page').then((m) => m.CashierPage)
  },
  {
    path: 'sales-history',
    title: 'Histórico de Vendas',
    canActivate: [roleGuard],
    data: { roles: SALES_ROLES },
    loadComponent: () => import('./pages/sales-history.page').then((m) => m.SalesHistoryPage)
  },
  {
    path: 'quotes',
    loadChildren: () => import('./pages/quotes/quotes.routes').then((m) => m.QUOTES_ROUTES)
  },
  {
    path: 'logistics',
    pathMatch: 'full',
    redirectTo: 'logistics/schedules'
  },
  ...LOGISTICS_ROUTES
    .filter((r) => Boolean(r.path))
    .map((r) => ({ ...r, path: `logistics/${r.path}` })),
  {
    path: 'invoice-entry',
    title: 'Entrada de NF',
    canActivate: [roleGuard],
    data: { roles: INVOICE_ENTRY_ROLES },
    loadComponent: () => import('./pages/invoice-entry.page').then((m) => m.InvoiceEntryPage)
  },
  ...crudRoutes(
    'expenses',
    'expenses',
    ['Despesas', 'Nova despesa', 'Editar despesa', 'Detalhes da despesa'],
    [EXPENSE_VIEW_ROLES, EXPENSE_MANAGE_ROLES, EXPENSE_MANAGE_ROLES],
    [
      () => import('./pages/expenses/expenses-list.page').then((m) => m.ExpensesListPage),
      () => import('./pages/expenses/expense-form.page').then((m) => m.ExpenseFormPage),
      () => import('./pages/expenses/expense-detail.page').then((m) => m.ExpenseDetailPage)
    ],
    ['FINANCIAL_CORE']
  ),
  financeRoute('finance', 'Financeiro inteligente', FINANCE_COMPLIANCE_ROLES, () => import('./pages/finance-compliance.page').then((m) => m.FinanceCompliancePage)),
  financeRoute('finance/foundation', 'Fundação Financeira', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-foundation.page').then((m) => m.FinanceFoundationPage)),
  financeRoute('finance/dre', 'DRE Gerencial', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-dre.page').then((m) => m.FinanceDrePage)),
  financeRoute('finance/cash-flow', 'Fluxo de Caixa', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-cash-flow.page').then((m) => m.FinanceCashFlowPage)),
  financeRoute('finance/indicators', 'Inteligência Administrativa', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-indicators.page').then((m) => m.FinanceIndicatorsPage)),
  financeRoute('finance/budget', 'Orçamento Empresarial', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-budget.page').then((m) => m.FinanceBudgetPage), ['FINANCIAL_CORE', 'ADVANCED_FINANCE']),
  financeRoute('finance/forecast', 'Planejamento & Forecast', FINANCE_FOUNDATION_ROLES, () => import('./pages/finance-forecast.page').then((m) => m.FinanceForecastPage), ['FINANCIAL_CORE', 'ADVANCED_FINANCE']),
  financeRoute('finance-operations', 'Financeiro operacional', FINANCE_ROLES, () => import('./pages/finance-operations.page').then((m) => m.FinanceOperationsPage)),
  financeRoute('reports', 'Relatorios', FINANCE_FOUNDATION_ROLES, () => import('./pages/reports.page').then((m) => m.ReportsPage)),
  ...tierBRoutes('expense-types', 'expenseTypes', ['Tipos de Despesa', 'Novo tipo de despesa', 'Editar tipo de despesa', 'Detalhes do tipo de despesa'], ['FINANCIAL_CORE']),
  ...tierBRoutes('payment-methods', 'paymentMethods', ['Formas de Pagamento', 'Nova forma de pagamento', 'Editar forma de pagamento', 'Detalhes da forma de pagamento']),
  {
    path: 'payment-conditions',
    title: 'Condições de Pagamento',
    canActivate: [roleGuard],
    data: { reuseOnQueryParams: true, roles: PAYMENT_CONDITION_VIEW_ROLES },
    loadComponent: () => import('./pages/payment-conditions.page').then((m) => m.PaymentConditionsPage)
  },
  {
    path: 'payment-conditions/new',
    title: 'Nova condição de pagamento',
    canActivate: [roleGuard],
    data: { mode: 'create', roles: PAYMENT_CONDITION_MANAGE_ROLES },
    loadComponent: () => import('./pages/payment-condition-form.page').then((m) => m.PaymentConditionFormPage)
  },
  {
    path: 'payment-conditions/:id/edit',
    title: 'Editar condição de pagamento',
    canActivate: [roleGuard],
    data: { mode: 'edit', roles: PAYMENT_CONDITION_MANAGE_ROLES },
    loadComponent: () => import('./pages/payment-condition-form.page').then((m) => m.PaymentConditionFormPage)
  },
  ...tierBRoutes('categories', 'categories', ['Categorias', 'Nova categoria', 'Editar categoria', 'Detalhes da categoria']),
  ...tierBRoutes('product-groups', 'productGroups', ['Grupos de Produtos', 'Novo grupo de produtos', 'Editar grupo de produtos', 'Detalhes do grupo de produtos']),
  ...tierBRoutes('menus', 'menus', ['Menus', 'Novo menu', 'Editar menu', 'Detalhes do menu']),
  ...tierBRoutes('profiles', 'profiles', ['Perfis', 'Novo perfil', 'Editar perfil', 'Detalhes do perfil']),
  {
    path: 'settings',
    title: 'Preferências',
    canActivate: [requireAuthGuard],
    data: { mode: 'personal' },
    loadComponent: () => import('./pages/settings.page').then((m) => m.SettingsPage)
  },
  {
    path: 'admin-settings',
    title: 'Administração',
    canActivate: [roleGuard],
    data: { mode: 'admin', roles: ADMIN_MANAGEMENT_ROLES },
    loadComponent: () => import('./pages/settings.page').then((m) => m.SettingsPage)
  },
  {
    path: '**',
    redirectTo: ''
  }
];
