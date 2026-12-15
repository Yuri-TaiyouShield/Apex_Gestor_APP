import { ApexRole } from './models';

export type ApexFeatureKey =
  | 'BASIC_PRICING'
  | 'FINANCIAL_CORE'
  | 'ADVANCED_FINANCE'
  | 'COMMISSION_OMNICHANNEL'
  | 'B2C_WHITE_LABEL'
  | 'MULTI_STORE_ROUTING'
  | 'SOFT_STOCK_ALLOCATION'
  | 'HIERARCHICAL_REPORTS'
  | 'LOGISTICS_DELIVERY';

export interface ApexNavItem {
  label: string;
  path: string;
  icon: string;
  audience: 'cliente' | 'staff' | 'both';
  group?: 'principal' | 'operacao' | 'gestao' | 'logistica' | 'admin';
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
  'ROLE_SUPERVISOR',
  'ROLE_ESTOQUISTA',
  'ROLE_MOTORISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE'
];
const SALES_ROLES: ApexRole[] = ['ROLE_SYSADMIN', 'ROLE_DONO', 'ROLE_DONO_GERENTE', 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ADMIN', 'ROLE_GERENTE'];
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
const CLIENT_MENU_ROLES: ApexRole[] = [...SALES_ROLES, 'ROLE_SUPERVISOR', 'ROLE_ADMINISTRACAO', 'ROLE_GESTOR', 'ROLE_AUDITOR', 'ROLE_CONTADOR'];
const SUPPLIER_MENU_ROLES: ApexRole[] = [...FINANCE_FOUNDATION_ROLES, 'ROLE_SUPERVISOR', 'ROLE_DESPACHANTE'];
const PRODUCT_MENU_ROLES: ApexRole[] = [...SUPPLIER_MENU_ROLES, 'ROLE_VENDEDOR', 'ROLE_CAIXA', 'ROLE_ESTOQUISTA'];
const LOGISTICS_CONFIG_ROLES: ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_GERENTE',
  'ROLE_GESTOR'
];
const LOGISTICS_FLEET_ROLES: ApexRole[] = [
  ...LOGISTICS_CONFIG_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_DESPACHANTE'
];
const LOGISTICS_SCHEDULE_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_VENDEDOR',
  'ROLE_CAIXA',
  'ROLE_ESTOQUISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE',
  'ROLE_MOTORISTA'
];
const LOGISTICS_PICKING_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_ESTOQUISTA',
  'ROLE_SEPARADOR',
  'ROLE_CONFERENTE'
];
const LOGISTICS_CONFERENCE_ROLES: ApexRole[] = [
  ...LOGISTICS_CONFIG_ROLES,
  'ROLE_SUPERVISOR',
  'ROLE_ESTOQUISTA',
  'ROLE_CONFERENTE'
];
const LOGISTICS_DISPATCH_ROLES: ApexRole[] = [
  ...LOGISTICS_FLEET_ROLES,
  'ROLE_ESTOQUISTA',
  'ROLE_CONFERENTE'
];
const LOGISTICS_DRIVER_ROLES: ApexRole[] = [
  'ROLE_MOTORISTA',
  ...LOGISTICS_FLEET_ROLES
];
const LOGISTICS_REPORTS_ROLES: ApexRole[] = [...LOGISTICS_FLEET_ROLES];

/**
 * Todos os itens dos Lotes 1 a 5 de Logistica e Entregas ja estao ativos em APEX_NAV_ITEMS.
 */
export const LOGISTICS_FUTURE_LOTS_MENU: ReadonlyArray<ApexNavItem & { lote: 4 | 5 }> = [];

export const APEX_NAV_ITEMS: ApexNavItem[] = [
  { label: 'Loja Online', path: '/store', icon: 'storefront-outline', audience: 'cliente', group: 'principal', requiredFeatures: ['B2C_WHITE_LABEL'] },
  { label: 'Carrinho', path: '/cart', icon: 'cart-outline', audience: 'cliente', group: 'principal', requiredFeatures: ['B2C_WHITE_LABEL'] },
  { label: 'Dashboard', path: '/', icon: 'bar-chart-outline', audience: 'staff', group: 'principal', allowedRoles: STAFF_ROLES },
  { label: 'PDV', path: '/pos', icon: 'cart-outline', audience: 'staff', group: 'principal', allowedRoles: SALES_ROLES },
  { label: 'Caixa', path: '/cashier', icon: 'cash-outline', audience: 'staff', group: 'principal', allowedRoles: CASHIER_ROLES },
  { label: 'Orçamentos', path: '/quotes', icon: 'document-text-outline', audience: 'staff', group: 'operacao', allowedRoles: CLIENT_MENU_ROLES },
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
    allowedRoles: [...FINANCE_FOUNDATION_ROLES, 'ROLE_DESPACHANTE', 'ROLE_ESTOQUISTA', 'ROLE_SUPERVISOR']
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
  { label: 'Agenda de Entregas', path: '/logistics/schedules', icon: 'calendar-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_SCHEDULE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Pedidos Pendentes', path: '/logistics/pending-orders', icon: 'clipboard-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_SCHEDULE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Controle de Separação', path: '/logistics/picking', icon: 'layers-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_PICKING_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Conferência de Mercadorias', path: '/logistics/conference', icon: 'checkmark-done-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_CONFERENCE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Ordens de Entrega', path: '/logistics/orders', icon: 'document-text-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_FLEET_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Cargas e Romaneios', path: '/logistics/loads', icon: 'list-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_FLEET_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Carregamento e Expedição', path: '/logistics/dispatch', icon: 'send-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_DISPATCH_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Acompanhamento de Entregas', path: '/logistics/tracking', icon: 'time-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_SCHEDULE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Painel do Motorista', path: '/logistics/driver', icon: 'navigate-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_DRIVER_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Frota e Equipes', path: '/logistics/fleet', icon: 'car-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_FLEET_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Regiões e Depósito', path: '/logistics/routes', icon: 'map-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_FLEET_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Parâmetros Logísticos', path: '/logistics/settings', icon: 'construct-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_CONFIG_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Dashboard de Entregas', path: '/logistics/dashboard', icon: 'speedometer-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_SCHEDULE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Ocorrências e Retornos', path: '/logistics/occurrences', icon: 'return-down-back-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_SCHEDULE_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Relatórios Logísticos', path: '/logistics/reports', icon: 'analytics-outline', audience: 'staff', group: 'logistica', allowedRoles: LOGISTICS_REPORTS_ROLES, requiredFeatures: ['LOGISTICS_DELIVERY'] },
  { label: 'Funcionários / Ponto', path: '/users', icon: 'person-circle-outline', audience: 'staff', group: 'admin', allowedRoles: USER_MENU_ROLES },
  { label: 'Administração', path: '/admin-settings', icon: 'shield-checkmark-outline', audience: 'staff', group: 'admin', allowedRoles: ADMIN_ACCESS_ROLES },
  { label: 'Preferências', path: '/settings', icon: 'settings-outline', audience: 'both', group: 'admin' }
];
