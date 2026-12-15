import { Routes } from '@angular/router';

import { featureGuard, requireAuthGuard, roleGuard } from '../../core/auth.guard';
import {
  LOGISTICS_CONFERENCE_EXECUTE_ROLES,
  LOGISTICS_DRIVER_ROLES,
  LOGISTICS_FLEET_ROLES,
  LOGISTICS_LOADING_CONFIRM_ROLES,
  LOGISTICS_LOAD_PLAN_ROLES,
  LOGISTICS_MANAGE_ROLES,
  LOGISTICS_ORDER_ISSUE_ROLES,
  LOGISTICS_PICKING_VIEW_ROLES,
  LOGISTICS_REPORTS_VIEW_ROLES,
  LOGISTICS_SCHEDULE_ROLES
} from './logistics.constants';

export const LOGISTICS_ROUTES: Routes = [
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'schedules'
  },
  {
    path: 'schedules',
    title: 'Agenda de Entregas',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_SCHEDULE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-schedules.page').then((m) => m.LogisticsSchedulesPage)
  },
  {
    path: 'pending-orders',
    title: 'Pedidos Pendentes de Entrega',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_SCHEDULE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-pending-orders.page').then((m) => m.LogisticsPendingOrdersPage)
  },
  {
    path: 'picking',
    title: 'Controle de Separação',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_PICKING_VIEW_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-picking.page').then((m) => m.LogisticsPickingPage)
  },
  {
    path: 'conference',
    title: 'Conferência de Mercadorias',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_CONFERENCE_EXECUTE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-conference.page').then((m) => m.LogisticsConferencePage)
  },
  {
    path: 'orders',
    title: 'Ordens de Entrega',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_ORDER_ISSUE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-orders.page').then((m) => m.LogisticsOrdersPage)
  },
  {
    path: 'loads',
    title: 'Cargas e Romaneios',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_LOAD_PLAN_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-loads.page').then((m) => m.LogisticsLoadsPage)
  },
  {
    path: 'dispatch',
    title: 'Carregamento e Expedição',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_LOADING_CONFIRM_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-dispatch.page').then((m) => m.LogisticsDispatchPage)
  },
  {
    path: 'tracking',
    title: 'Acompanhamento de Entregas',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_SCHEDULE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-tracking.page').then((m) => m.LogisticsTrackingPage)
  },
  {
    path: 'driver',
    title: 'Painel do Motorista',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_DRIVER_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-driver.page').then((m) => m.LogisticsDriverPage)
  },
  {
    path: 'fleet',
    title: 'Frota, Motoristas e Ajudantes',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_FLEET_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-fleet.page').then((m) => m.LogisticsFleetPage)
  },
  {
    path: 'routes',
    title: 'Regiões, Rotas e Endereçamento',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_FLEET_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-routes.page').then((m) => m.LogisticsRoutesPage)
  },
  {
    path: 'settings',
    title: 'Parâmetros Logísticos e Calendário',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_MANAGE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-settings.page').then((m) => m.LogisticsSettingsPage)
  },
  {
    path: 'dashboard',
    title: 'Dashboard de Entregas',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_SCHEDULE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-dashboard.page').then((m) => m.LogisticsDashboardPage)
  },
  {
    path: 'occurrences',
    title: 'Ocorrências e Retornos',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_SCHEDULE_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-occurrences.page').then((m) => m.LogisticsOccurrencesPage)
  },
  {
    path: 'reports',
    title: 'Relatórios Logísticos',
    canActivate: [requireAuthGuard, roleGuard, featureGuard],
    data: { roles: LOGISTICS_REPORTS_VIEW_ROLES, features: ['LOGISTICS_DELIVERY'] },
    loadComponent: () => import('./logistics-reports.page').then((m) => m.LogisticsReportsPage)
  }
];
