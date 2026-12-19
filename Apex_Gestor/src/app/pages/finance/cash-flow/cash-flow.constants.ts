export type CashFlowTab = 'realizado' | 'previsto' | 'projetado' | 'calendario' | 'conciliacao';

export const CASH_FLOW_EDIT_ROLES: readonly string[] = [
  'ROLE_SYSADMIN',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS'
];

export function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

export function monthStartIsoDate(): string {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth(), 1).toISOString().slice(0, 10);
}

export function monthEndIsoDate(): string {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth() + 1, 0).toISOString().slice(0, 10);
}
