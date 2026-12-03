import { Routes } from '@angular/router';

import { featureGuard, requireAuthGuard, roleGuard } from './core/auth.guard';
import { TIER_B_ROLE_POLICIES } from './pages/entity-crud.constants';
import { EXPENSE_MANAGE_ROLES, EXPENSE_VIEW_ROLES } from './pages/expenses/expenses.constants';
import {
  PAYMENT_CONDITION_MANAGE_ROLES,
  PAYMENT_CONDITION_VIEW_ROLES
} from './pages/payment-conditions.constants';
import {
  PRODUCT_CREATE_ROLES,
  PRODUCT_EDIT_ROLES,
  PRODUCT_VIEW_ROLES
} from './pages/products/products.constants';
import { SUPPLIER_VIEW_ROLES, SUPPLIER_WRITE_ROLES } from './pages/suppliers/suppliers.constants';
import { USER_MANAGE_ROLES, USER_VIEW_ROLES } from './pages/users/users.constants';

const STAFF_DASHBOARD_ROLES = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_DESPACHANTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_ADMIN_MASTER',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_ADVOGADO',
  'ROLE_SUPERVISOR'
];
const MANAGER_ROLES = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const ADMIN_MANAGEMENT_ROLES = [...MANAGER_ROLES, 'ROLE_ADMIN_MASTER', 'ROLE_ADMINISTRACAO'];
const FINANCE_ROLES = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_AUDITOR', 'ROLE_CONTADOR', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const FINANCE_COMPLIANCE_ROLES = [...FINANCE_ROLES, 'ROLE_ADVOGADO'];
const FINANCE_FOUNDATION_ROLES = [
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_ADMIN_MASTER',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_SYSADMIN'
];
const CASHIER_ROLES = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const SALES_ROLES = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_GERENTE'];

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
  {
    path: 'products',
    title: 'Produtos',
    canActivate: [roleGuard],
    data: { entity: 'products', reuseOnQueryParams: true, roles: PRODUCT_VIEW_ROLES },
    loadComponent: () => import('./pages/products/products-list.page').then((m) => m.ProductsListPage)
  },
  {
    path: 'products/new',
    title: 'Novo produto',
    canActivate: [roleGuard],
    data: { mode: 'create', roles: PRODUCT_CREATE_ROLES },
    loadComponent: () => import('./pages/products/product-form.page').then((m) => m.ProductFormPage)
  },
  {
    path: 'products/:id/edit',
    title: 'Editar produto',
    canActivate: [roleGuard],
    data: { mode: 'edit', roles: PRODUCT_EDIT_ROLES },
    loadComponent: () => import('./pages/products/product-form.page').then((m) => m.ProductFormPage)
  },
  {
    path: 'products/:id',
    title: 'Detalhes do produto',
    canActivate: [roleGuard],
    data: { mode: 'detail', roles: PRODUCT_VIEW_ROLES },
    loadComponent: () => import('./pages/products/product-detail.page').then((m) => m.ProductDetailPage)
  },
  {
    path: 'clients',
    title: 'Clientes',
    canActivate: [roleGuard],
    data: {
      entity: 'clients',
      reuseOnQueryParams: true,
      roles: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR', 'ROLE_AUDITOR', 'ROLE_CONTADOR']
    },
    loadComponent: () => import('./pages/clients/clients-list.page').then((m) => m.ClientsListPage)
  },
  {
    path: 'clients/new',
    title: 'Novo cliente',
    canActivate: [roleGuard],
    data: {
      mode: 'create',
      roles: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR', 'ROLE_VENDEDOR']
    },
    loadComponent: () => import('./pages/clients/client-form.page').then((m) => m.ClientFormPage)
  },
  {
    path: 'clients/:id/edit',
    title: 'Editar cliente',
    canActivate: [roleGuard],
    data: {
      mode: 'edit',
      roles: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR']
    },
    loadComponent: () => import('./pages/clients/client-form.page').then((m) => m.ClientFormPage)
  },
  {
    path: 'clients/:id',
    title: 'Detalhes do cliente',
    canActivate: [roleGuard],
    data: {
      mode: 'detail',
      roles: ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_GERENTE', 'ROLE_GESTOR', 'ROLE_SUPERVISOR', 'ROLE_AUDITOR', 'ROLE_CONTADOR']
    },
    loadComponent: () => import('./pages/clients/client-detail.page').then((m) => m.ClientDetailPage)
  },
  {
    path: 'suppliers',
    title: 'Fornecedores',
    canActivate: [roleGuard],
    data: { entity: 'suppliers', reuseOnQueryParams: true, roles: SUPPLIER_VIEW_ROLES },
    loadComponent: () => import('./pages/suppliers/suppliers-list.page').then((m) => m.SuppliersListPage)
  },
  {
    path: 'suppliers/new',
    title: 'Novo fornecedor',
    canActivate: [roleGuard],
    data: { mode: 'create', roles: SUPPLIER_WRITE_ROLES },
    loadComponent: () => import('./pages/suppliers/supplier-form.page').then((m) => m.SupplierFormPage)
  },
  {
    path: 'suppliers/:id/edit',
    title: 'Editar fornecedor',
    canActivate: [roleGuard],
    data: { mode: 'edit', roles: SUPPLIER_WRITE_ROLES },
    loadComponent: () => import('./pages/suppliers/supplier-form.page').then((m) => m.SupplierFormPage)
  },
  {
    path: 'suppliers/:id',
    title: 'Detalhes do fornecedor',
    canActivate: [roleGuard],
    data: { mode: 'detail', roles: SUPPLIER_VIEW_ROLES },
    loadComponent: () => import('./pages/suppliers/supplier-detail.page').then((m) => m.SupplierDetailPage)
  },
  {
    path: 'users',
    title: 'Funcionários e Usuários',
    canActivate: [roleGuard],
    data: { entity: 'users', reuseOnQueryParams: true, roles: USER_VIEW_ROLES },
    loadComponent: () => import('./pages/users/users-list.page').then((m) => m.UsersListPage)
  },
  {
    path: 'users/new',
    title: 'Novo funcionário',
    canActivate: [roleGuard],
    data: { mode: 'create', roles: USER_MANAGE_ROLES },
    loadComponent: () => import('./pages/users/user-form.page').then((m) => m.UserFormPage)
  },
  {
    path: 'users/:id/edit',
    title: 'Editar funcionário',
    canActivate: [roleGuard],
    data: { mode: 'edit', roles: USER_MANAGE_ROLES },
    loadComponent: () => import('./pages/users/user-form.page').then((m) => m.UserFormPage)
  },
  {
    path: 'users/:id',
    title: 'Detalhes do funcionário',
    canActivate: [roleGuard],
    data: { mode: 'detail', roles: USER_VIEW_ROLES },
    loadComponent: () => import('./pages/users/user-detail.page').then((m) => m.UserDetailPage)
  },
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
    path: 'invoice-entry',
    title: 'Entrada de NF',
    canActivate: [roleGuard],
    data: {
      roles: [
        'ROLE_SYSADMIN',
        'ROLE_DONO',
        'ROLE_DONO_GERENTE',
        'ROLE_FINANCEIRO',
        'ROLE_FINANCAS',
        'ROLE_DESPACHANTE',
        'ROLE_ESTOQUISTA',
        'ROLE_SUPERVISOR',
        'ROLE_GESTOR',
        'ROLE_ADMIN',
        'ROLE_ADMINISTRACAO',
        'ROLE_ADMIN_MASTER',
        'ROLE_GERENTE'
      ]
    },
    loadComponent: () => import('./pages/invoice-entry.page').then((m) => m.InvoiceEntryPage)
  },
  {
    path: 'expenses',
    title: 'Despesas',
    canActivate: [roleGuard, featureGuard],
    data: { entity: 'expenses', reuseOnQueryParams: true, roles: EXPENSE_VIEW_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/expenses/expenses-list.page').then((m) => m.ExpensesListPage)
  },
  {
    path: 'expenses/new',
    title: 'Nova despesa',
    canActivate: [roleGuard, featureGuard],
    data: { mode: 'create', roles: EXPENSE_MANAGE_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/expenses/expense-form.page').then((m) => m.ExpenseFormPage)
  },
  {
    path: 'expenses/:id/edit',
    title: 'Editar despesa',
    canActivate: [roleGuard, featureGuard],
    data: { mode: 'edit', roles: EXPENSE_MANAGE_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/expenses/expense-form.page').then((m) => m.ExpenseFormPage)
  },
  {
    path: 'expenses/:id',
    title: 'Detalhes da despesa',
    canActivate: [roleGuard, featureGuard],
    data: { mode: 'detail', roles: EXPENSE_VIEW_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/expenses/expense-detail.page').then((m) => m.ExpenseDetailPage)
  },
  {
    path: 'finance',
    title: 'Financeiro inteligente',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_COMPLIANCE_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-compliance.page').then((m) => m.FinanceCompliancePage)
  },
  {
    path: 'finance/foundation',
    title: 'Fundação Financeira',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-foundation.page').then((m) => m.FinanceFoundationPage)
  },
  {
    path: 'finance/dre',
    title: 'DRE Gerencial',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-dre.page').then((m) => m.FinanceDrePage)
  },
  {
    path: 'finance/cash-flow',
    title: 'Fluxo de Caixa',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-cash-flow.page').then((m) => m.FinanceCashFlowPage)
  },
  {
    path: 'finance/indicators',
    title: 'Inteligência Administrativa',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-indicators.page').then((m) => m.FinanceIndicatorsPage)
  },
  {
    path: 'finance/budget',
    title: 'Orçamento Empresarial',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE', 'ADVANCED_FINANCE'] },
    loadComponent: () => import('./pages/finance-budget.page').then((m) => m.FinanceBudgetPage)
  },
  {
    path: 'finance/forecast',
    title: 'Planejamento & Forecast',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE', 'ADVANCED_FINANCE'] },
    loadComponent: () => import('./pages/finance-forecast.page').then((m) => m.FinanceForecastPage)
  },
  {
    path: 'finance-operations',
    title: 'Financeiro operacional',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/finance-operations.page').then((m) => m.FinanceOperationsPage)
  },
  {
    path: 'reports',
    title: 'Relatorios',
    canActivate: [roleGuard, featureGuard],
    data: { roles: FINANCE_FOUNDATION_ROLES, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/reports.page').then((m) => m.ReportsPage)
  },
  {
    path: 'expense-types',
    title: 'Tipos de Despesa',
    canActivate: [roleGuard, featureGuard],
    data: { entity: 'expenseTypes', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['expenseTypes'].view, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'expense-types/new',
    title: 'Novo tipo de despesa',
    canActivate: [roleGuard, featureGuard],
    data: { entity: 'expenseTypes', mode: 'create', roles: TIER_B_ROLE_POLICIES['expenseTypes'].create, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'expense-types/:id/edit',
    title: 'Editar tipo de despesa',
    canActivate: [roleGuard, featureGuard],
    data: { entity: 'expenseTypes', mode: 'edit', roles: TIER_B_ROLE_POLICIES['expenseTypes'].edit, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'expense-types/:id',
    title: 'Detalhes do tipo de despesa',
    canActivate: [roleGuard, featureGuard],
    data: { entity: 'expenseTypes', mode: 'detail', roles: TIER_B_ROLE_POLICIES['expenseTypes'].view, features: ['FINANCIAL_CORE'] },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
  {
    path: 'payment-methods',
    title: 'Formas de Pagamento',
    canActivate: [roleGuard],
    data: { entity: 'paymentMethods', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['paymentMethods'].view },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'payment-methods/new',
    title: 'Nova forma de pagamento',
    canActivate: [roleGuard],
    data: { entity: 'paymentMethods', mode: 'create', roles: TIER_B_ROLE_POLICIES['paymentMethods'].create },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'payment-methods/:id/edit',
    title: 'Editar forma de pagamento',
    canActivate: [roleGuard],
    data: { entity: 'paymentMethods', mode: 'edit', roles: TIER_B_ROLE_POLICIES['paymentMethods'].edit },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'payment-methods/:id',
    title: 'Detalhes da forma de pagamento',
    canActivate: [roleGuard],
    data: { entity: 'paymentMethods', mode: 'detail', roles: TIER_B_ROLE_POLICIES['paymentMethods'].view },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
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
  {
    path: 'categories',
    title: 'Categorias',
    canActivate: [roleGuard],
    data: { entity: 'categories', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['categories'].view },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'categories/new',
    title: 'Nova categoria',
    canActivate: [roleGuard],
    data: { entity: 'categories', mode: 'create', roles: TIER_B_ROLE_POLICIES['categories'].create },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'categories/:id/edit',
    title: 'Editar categoria',
    canActivate: [roleGuard],
    data: { entity: 'categories', mode: 'edit', roles: TIER_B_ROLE_POLICIES['categories'].edit },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'categories/:id',
    title: 'Detalhes da categoria',
    canActivate: [roleGuard],
    data: { entity: 'categories', mode: 'detail', roles: TIER_B_ROLE_POLICIES['categories'].view },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
  {
    path: 'product-groups',
    title: 'Grupos de Produtos',
    canActivate: [roleGuard],
    data: { entity: 'productGroups', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['productGroups'].view },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'product-groups/new',
    title: 'Novo grupo de produtos',
    canActivate: [roleGuard],
    data: { entity: 'productGroups', mode: 'create', roles: TIER_B_ROLE_POLICIES['productGroups'].create },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'product-groups/:id/edit',
    title: 'Editar grupo de produtos',
    canActivate: [roleGuard],
    data: { entity: 'productGroups', mode: 'edit', roles: TIER_B_ROLE_POLICIES['productGroups'].edit },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'product-groups/:id',
    title: 'Detalhes do grupo de produtos',
    canActivate: [roleGuard],
    data: { entity: 'productGroups', mode: 'detail', roles: TIER_B_ROLE_POLICIES['productGroups'].view },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
  {
    path: 'menus',
    title: 'Menus',
    canActivate: [roleGuard],
    data: { entity: 'menus', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['menus'].view },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'menus/new',
    title: 'Novo menu',
    canActivate: [roleGuard],
    data: { entity: 'menus', mode: 'create', roles: TIER_B_ROLE_POLICIES['menus'].create },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'menus/:id/edit',
    title: 'Editar menu',
    canActivate: [roleGuard],
    data: { entity: 'menus', mode: 'edit', roles: TIER_B_ROLE_POLICIES['menus'].edit },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'menus/:id',
    title: 'Detalhes do menu',
    canActivate: [roleGuard],
    data: { entity: 'menus', mode: 'detail', roles: TIER_B_ROLE_POLICIES['menus'].view },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
  {
    path: 'profiles',
    title: 'Perfis',
    canActivate: [roleGuard],
    data: { entity: 'profiles', reuseOnQueryParams: true, roles: TIER_B_ROLE_POLICIES['profiles'].view },
    loadComponent: () => import('./pages/entity-list.page').then((m) => m.EntityListPage)
  },
  {
    path: 'profiles/new',
    title: 'Novo perfil',
    canActivate: [roleGuard],
    data: { entity: 'profiles', mode: 'create', roles: TIER_B_ROLE_POLICIES['profiles'].create },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'profiles/:id/edit',
    title: 'Editar perfil',
    canActivate: [roleGuard],
    data: { entity: 'profiles', mode: 'edit', roles: TIER_B_ROLE_POLICIES['profiles'].edit },
    loadComponent: () => import('./pages/entity-form.page').then((m) => m.EntityFormPage)
  },
  {
    path: 'profiles/:id',
    title: 'Detalhes do perfil',
    canActivate: [roleGuard],
    data: { entity: 'profiles', mode: 'detail', roles: TIER_B_ROLE_POLICIES['profiles'].view },
    loadComponent: () => import('./pages/entity-detail.page').then((m) => m.EntityDetailPage)
  },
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
