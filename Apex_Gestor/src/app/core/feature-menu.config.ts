import { ApexRole } from './models';

export type ApexFeatureKey =
  | 'BASIC_PRICING'
  | 'FINANCIAL_CORE'
  | 'ADVANCED_FINANCE'
  | 'COMMISSION_OMNICHANNEL'
  | 'B2C_WHITE_LABEL'
  | 'MULTI_STORE_ROUTING'
  | 'SOFT_STOCK_ALLOCATION'
  | 'HIERARCHICAL_REPORTS';

export interface ApexNavItem {
  label: string;
  path: string;
  icon: string;
  audience: 'cliente' | 'staff' | 'both';
  group?: 'principal' | 'operacao' | 'gestao' | 'admin';
  allowedRoles?: ApexRole[];
  requiredFeatures?: ApexFeatureKey[];
  minimumTier?: 'Essential' | 'Growth' | 'Premium';
}

const STAFF_ROLES: ApexRole[] = [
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
const SALES_ROLES: ApexRole[] = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const PRODUCT_MENU_ROLES: ApexRole[] = [
  ...SALES_ROLES,
  'ROLE_ADMINISTRACAO',
  'ROLE_GESTOR',
  'ROLE_ADMIN_MASTER',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE',
  'ROLE_ESTOQUISTA'
];
const CLIENT_MENU_ROLES: ApexRole[] = [...SALES_ROLES, 'ROLE_SUPERVISOR', 'ROLE_ADMINISTRACAO', 'ROLE_GESTOR', 'ROLE_AUDITOR', 'ROLE_CONTADOR'];
const SUPPLIER_MENU_ROLES: ApexRole[] = [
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
const CASHIER_ROLES: ApexRole[] = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const ADMIN_ACCESS_ROLES: ApexRole[] = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_ADMIN', 'ROLE_ADMINISTRACAO', 'ROLE_ADMIN_MASTER', 'ROLE_GERENTE'];
const USER_MENU_ROLES: ApexRole[] = [...ADMIN_ACCESS_ROLES, 'ROLE_GESTOR'];
const FINANCE_ROLES: ApexRole[] = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_FINANCEIRO', 'ROLE_FINANCAS', 'ROLE_ADMIN', 'ROLE_GERENTE'];
const FINANCE_COMPLIANCE_ROLES: ApexRole[] = [...FINANCE_ROLES, 'ROLE_AUDITOR', 'ROLE_CONTADOR', 'ROLE_ADVOGADO'];
const FINANCE_FOUNDATION_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO_GERENTE',
  'ROLE_DONO',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS',
  'ROLE_AUDITOR',
  'ROLE_CONTADOR',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_ADMIN_MASTER'
];

export const APEX_NAV_ITEMS: ApexNavItem[] = [
  { label: 'Loja Online', path: '/store', icon: 'storefront-outline', audience: 'cliente', group: 'principal', requiredFeatures: ['B2C_WHITE_LABEL'] },
  { label: 'Carrinho', path: '/cart', icon: 'cart-outline', audience: 'cliente', group: 'principal', requiredFeatures: ['B2C_WHITE_LABEL'] },
  { label: 'Dashboard', path: '/', icon: 'bar-chart-outline', audience: 'staff', group: 'principal', allowedRoles: STAFF_ROLES },
  { label: 'PDV', path: '/pos', icon: 'cart-outline', audience: 'staff', group: 'principal', allowedRoles: SALES_ROLES },
  { label: 'Caixa', path: '/cashier', icon: 'cash-outline', audience: 'staff', group: 'principal', allowedRoles: CASHIER_ROLES },
  { label: 'Histórico de Vendas', path: '/sales-history', icon: 'receipt-outline', audience: 'staff', group: 'operacao', allowedRoles: SALES_ROLES },
  { label: 'Produtos / Estoque', path: '/products', icon: 'cube-outline', audience: 'staff', group: 'operacao', allowedRoles: PRODUCT_MENU_ROLES },
  { label: 'Clientes CRM', path: '/clients', icon: 'people-outline', audience: 'staff', group: 'operacao', allowedRoles: CLIENT_MENU_ROLES },
  { label: 'Fornecedores', path: '/suppliers', icon: 'business-outline', audience: 'staff', group: 'operacao', allowedRoles: SUPPLIER_MENU_ROLES },
  {
    label: 'Compras / NF',
    path: '/invoice-entry',
    icon: 'document-text-outline',
    audience: 'staff',
    group: 'operacao',
    allowedRoles: [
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
  { label: 'Compliance Financeiro', path: '/finance', icon: 'shield-checkmark-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_COMPLIANCE_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Financeiro', path: '/finance-operations', icon: 'receipt-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Fundação Financeira', path: '/finance/foundation', icon: 'layers-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'DRE Gerencial', path: '/finance/dre', icon: 'analytics-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Fluxo de Caixa', path: '/finance/cash-flow', icon: 'wallet-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Inteligência Administrativa', path: '/finance/indicators', icon: 'calculator-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Orçamento Empresarial', path: '/finance/budget', icon: 'pie-chart-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE', 'ADVANCED_FINANCE'] },
  { label: 'Planejamento & Forecast', path: '/finance/forecast', icon: 'trending-up-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE', 'ADVANCED_FINANCE'] },
  { label: 'Condições de Pagamento', path: '/payment-conditions', icon: 'card-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_ROLES },
  { label: 'Relatórios', path: '/reports', icon: 'bar-chart-outline', audience: 'staff', group: 'gestao', allowedRoles: FINANCE_FOUNDATION_ROLES, requiredFeatures: ['FINANCIAL_CORE'] },
  { label: 'Funcionários / Ponto', path: '/users', icon: 'person-circle-outline', audience: 'staff', group: 'admin', allowedRoles: USER_MENU_ROLES },
  { label: 'Administração', path: '/admin-settings', icon: 'shield-checkmark-outline', audience: 'staff', group: 'admin', allowedRoles: ADMIN_ACCESS_ROLES },
  { label: 'Preferências', path: '/settings', icon: 'settings-outline', audience: 'both', group: 'admin' }
];
