import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { routes } from '../../app.routes';
import { AuthService } from '../../core/auth.service';
import { APEX_NAV_ITEMS, LOGISTICS_FUTURE_LOTS_MENU } from '../../core/feature-menu.config';
import { SessionService } from '../../core/session.service';
import { TenantFeatureService } from '../../core/tenant-feature.service';
import { LogisticsConferencePage } from './logistics-conference.page';
import { LogisticsDashboardPage } from './logistics-dashboard.page';
import { LogisticsDispatchPage } from './logistics-dispatch.page';
import { LogisticsDriverPage } from './logistics-driver.page';
import { LogisticsFleetPage } from './logistics-fleet.page';
import { LogisticsLoadsPage } from './logistics-loads.page';
import { LogisticsOccurrencesPage } from './logistics-occurrences.page';
import { LogisticsOrdersPage } from './logistics-orders.page';
import { LogisticsPendingOrdersPage } from './logistics-pending-orders.page';
import { LogisticsPickingPage } from './logistics-picking.page';
import { LogisticsReportsPage } from './logistics-reports.page';
import { LogisticsRoutesPage } from './logistics-routes.page';
import { LogisticsSchedulesPage } from './logistics-schedules.page';
import { LogisticsSettingsPage } from './logistics-settings.page';
import { LogisticsTrackingPage } from './logistics-tracking.page';
import { LOGISTICS_ROUTES } from './logistics.routes';
import {
  LOGISTICS_CONFERENCE_EXECUTE_ROLES,
  LOGISTICS_CONFERENCE_RETURN_ROLES,
  LOGISTICS_COUNTER_PICKUP_ROLES,
  LOGISTICS_DISPATCH_AUTHORIZE_ROLES,
  LOGISTICS_DIVERGENCE_APPROVE_ROLES,
  LOGISTICS_DRIVER_ROLES,
  LOGISTICS_LOADING_CONFIRM_ROLES,
  LOGISTICS_LOAD_PLAN_ROLES,
  LOGISTICS_MANAGE_ROLES,
  LOGISTICS_OCCURRENCE_MANAGE_ROLES,
  LOGISTICS_ORDER_ISSUE_ROLES,
  LOGISTICS_PICKING_EXECUTE_ROLES,
  LOGISTICS_PICKING_VIEW_ROLES,
  LOGISTICS_POD_REGISTER_ROLES,
  LOGISTICS_REPORTS_VIEW_ROLES,
  LOGISTICS_RETURN_STOCK_AUTH_ROLES,
  LOGISTICS_SCHEDULE_ROLES,
  acaoDestinoRetornoLabel,
  agendamentoStatusLabel,
  agendamentoStatusTone,
  cargaStatusLabel,
  cargaStatusTone,
  condicaoFisicaRetornoLabel,
  conferenciaStatusLabel,
  conferenciaStatusTone,
  divergenciaStatusLabel,
  divergenciaStatusTone,
  encaminhamentoLabel,
  encaminhamentoOcorrenciaLabel,
  etapaHistoricoLabel,
  etapaHistoricoTone,
  modalidadeLabel,
  modalidadeTone,
  notificacaoCanalLabel,
  notificacaoEventoLabel,
  notificacaoStatusLabel,
  notificacaoStatusTone,
  ordemEntregaStatusLabel,
  ordemEntregaStatusTone,
  origemEventoLabel,
  paradaStatusLabel,
  paradaStatusTone,
  separacaoItemStatusLabel,
  separacaoItemStatusTone,
  separacaoStatusLabel,
  separacaoStatusTone,
  statusOcorrenciaLabel,
  statusOcorrenciaTone,
  statusRetornoLabel,
  statusRetornoTone,
  tipoDocumentoOrdemLabel,
  tipoEntregaPodLabel,
  tipoEntregaPodTone,
  tipoLoteLabel,
  tipoOcorrenciaLabel
} from './logistics.constants';

describe('Logistics routes, features and constants', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('registra grupo Logistica e Entregas no menu e sub-rotas lazy em /logistics sem ROLE_ADMIN_MASTER', async () => {
    const schedulesAppRoute = routes.find((r) => r.path === 'logistics/schedules');
    expect(schedulesAppRoute?.data?.['features']).toEqual(['LOGISTICS_DELIVERY']);
    expect(routes.find((r) => r.path === 'logistics')?.redirectTo).toBe('logistics/schedules');

    const schedulesRoute = LOGISTICS_ROUTES.find((r) => r.path === 'schedules');
    const pendingRoute = LOGISTICS_ROUTES.find((r) => r.path === 'pending-orders');
    const pickingRoute = LOGISTICS_ROUTES.find((r) => r.path === 'picking');
    const conferenceRoute = LOGISTICS_ROUTES.find((r) => r.path === 'conference');
    const ordersRoute = LOGISTICS_ROUTES.find((r) => r.path === 'orders');
    const loadsRoute = LOGISTICS_ROUTES.find((r) => r.path === 'loads');
    const dispatchRoute = LOGISTICS_ROUTES.find((r) => r.path === 'dispatch');
    const trackingRoute = LOGISTICS_ROUTES.find((r) => r.path === 'tracking');
    const driverRoute = LOGISTICS_ROUTES.find((r) => r.path === 'driver');
    const fleetRoute = LOGISTICS_ROUTES.find((r) => r.path === 'fleet');
    const routesRoute = LOGISTICS_ROUTES.find((r) => r.path === 'routes');
    const settingsRoute = LOGISTICS_ROUTES.find((r) => r.path === 'settings');
    const dashboardRoute = LOGISTICS_ROUTES.find((r) => r.path === 'dashboard');
    const occurrencesRoute = LOGISTICS_ROUTES.find((r) => r.path === 'occurrences');
    const reportsRoute = LOGISTICS_ROUTES.find((r) => r.path === 'reports');

    expect(await schedulesRoute?.loadComponent?.()).toBe(LogisticsSchedulesPage);
    expect(await pendingRoute?.loadComponent?.()).toBe(LogisticsPendingOrdersPage);
    expect(await pickingRoute?.loadComponent?.()).toBe(LogisticsPickingPage);
    expect(await conferenceRoute?.loadComponent?.()).toBe(LogisticsConferencePage);
    expect(await ordersRoute?.loadComponent?.()).toBe(LogisticsOrdersPage);
    expect(await loadsRoute?.loadComponent?.()).toBe(LogisticsLoadsPage);
    expect(await dispatchRoute?.loadComponent?.()).toBe(LogisticsDispatchPage);
    expect(await trackingRoute?.loadComponent?.()).toBe(LogisticsTrackingPage);
    expect(await driverRoute?.loadComponent?.()).toBe(LogisticsDriverPage);
    expect(await fleetRoute?.loadComponent?.()).toBe(LogisticsFleetPage);
    expect(await routesRoute?.loadComponent?.()).toBe(LogisticsRoutesPage);
    expect(await settingsRoute?.loadComponent?.()).toBe(LogisticsSettingsPage);
    expect(await dashboardRoute?.loadComponent?.()).toBe(LogisticsDashboardPage);
    expect(await occurrencesRoute?.loadComponent?.()).toBe(LogisticsOccurrencesPage);
    expect(await reportsRoute?.loadComponent?.()).toBe(LogisticsReportsPage);

    const logNavItems = APEX_NAV_ITEMS.filter((i) => i.group === 'logistica');
    expect(logNavItems.map((i) => i.path)).toEqual([
      '/logistics/schedules',
      '/logistics/pending-orders',
      '/logistics/picking',
      '/logistics/conference',
      '/logistics/orders',
      '/logistics/loads',
      '/logistics/dispatch',
      '/logistics/tracking',
      '/logistics/driver',
      '/logistics/fleet',
      '/logistics/routes',
      '/logistics/settings',
      '/logistics/dashboard',
      '/logistics/occurrences',
      '/logistics/reports'
    ]);
    for (const item of logNavItems) {
      expect(item.allowedRoles).not.toContain('ROLE_ADMIN_MASTER');
    }
    expect(LOGISTICS_SCHEDULE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_MANAGE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_PICKING_VIEW_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_PICKING_EXECUTE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_CONFERENCE_EXECUTE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_DIVERGENCE_APPROVE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_DIVERGENCE_APPROVE_ROLES).not.toContain('ROLE_CONFERENTE');
    expect(LOGISTICS_COUNTER_PICKUP_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_ORDER_ISSUE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_LOAD_PLAN_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_LOADING_CONFIRM_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_DISPATCH_AUTHORIZE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_POD_REGISTER_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_POD_REGISTER_ROLES).toContain('ROLE_MOTORISTA');
    expect(LOGISTICS_DRIVER_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_DRIVER_ROLES).toContain('ROLE_MOTORISTA');
    expect(LOGISTICS_OCCURRENCE_MANAGE_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_OCCURRENCE_MANAGE_ROLES).toContain('ROLE_MOTORISTA');
    expect(LOGISTICS_CONFERENCE_RETURN_ROLES).toContain('ROLE_CONFERENTE');
    expect(LOGISTICS_RETURN_STOCK_AUTH_ROLES).toContain('ROLE_ESTOQUISTA');
    expect(LOGISTICS_REPORTS_VIEW_ROLES).not.toContain('ROLE_ADMIN_MASTER');
    expect(LOGISTICS_REPORTS_VIEW_ROLES).not.toContain('ROLE_MOTORISTA');
    expect(LOGISTICS_MANAGE_ROLES).not.toContain('ROLE_SUPERVISOR');
    expect(LOGISTICS_MANAGE_ROLES).not.toContain('ROLE_DESPACHANTE');
    expect(LOGISTICS_FUTURE_LOTS_MENU.length).toBe(0);
  });

  it('reconhece feature LOGISTICS_DELIVERY e novas roles operacionais', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    const features = TestBed.inject(TenantFeatureService);
    const session = TestBed.inject(SessionService);
    const auth = TestBed.inject(AuthService);

    features.updateFromEntitlement({
      empresaId: 1,
      tenantCode: 'apex',
      tenantName: 'Apex',
      subscriptionTier: 'Growth',
      features: ['LOGISTICS_DELIVERY'],
      status: 'ATIVO',
      gracePeriodHoras: 0,
      emGracePeriod: false
    });
    expect(features.hasFeature('LOGISTICS_DELIVERY')).toBeTrue();

    session.setRoles(['ROLE_MOTORISTA']);
    expect(session.roleLabel()).toBe('Motorista');
    session.setRoles(['ROLE_SEPARADOR']);
    expect(session.roleLabel()).toBe('Separador');
    session.setRoles(['ROLE_CONFERENTE']);
    expect(session.roleLabel()).toBe('Conferente');

    expect(auth.personaFromRoles(['ROLE_MOTORISTA'])).toBe('vendedor');
    expect(auth.personaFromRoles(['ROLE_SEPARADOR'])).toBe('vendedor');
    expect(auth.personaFromRoles(['ROLE_CONFERENTE'])).toBe('vendedor');
  });

  it('formata labels e tones logisticos alinhados a AgendamentoStatus do backend', () => {
    expect(modalidadeLabel('RETIRADA_IMEDIATA')).toBe('Retirada no Ato');
    expect(modalidadeLabel(null)).toBe('Não definida');
    expect(modalidadeTone('ENTREGA_DOMICILIO')).toBe('info');
    expect(modalidadeTone(undefined)).toBe('neutral');
    expect(agendamentoStatusLabel('PRONTO_RETIRADA')).toBe('Pronto p/ Retirada');
    expect(agendamentoStatusLabel('CONCLUIDO')).toBe('Concluído');
    expect(agendamentoStatusLabel(undefined)).toBe('-');
    expect(agendamentoStatusTone('CONCLUIDO')).toBe('success');
    expect(agendamentoStatusTone('CANCELADO')).toBe('danger');
    expect(agendamentoStatusTone(null)).toBe('neutral');

    expect(separacaoStatusLabel('AGUARDANDO_CONFERENCIA')).toBe('Aguardando Conferência');
    expect(separacaoStatusLabel(null)).toBe('-');
    expect(separacaoStatusTone('COM_DIVERGENCIA')).toBe('danger');
    expect(separacaoStatusTone(undefined)).toBe('neutral');
    expect(tipoLoteLabel('AGRUPADA')).toBe('Agrupada (Onda)');
    expect(tipoLoteLabel(null)).toBe('-');
    expect(separacaoItemStatusLabel('PARCIAL')).toBe('Parcial');
    expect(separacaoItemStatusLabel(undefined)).toBe('-');
    expect(separacaoItemStatusTone('CONFERIDO')).toBe('success');
    expect(separacaoItemStatusTone(null)).toBe('neutral');
    expect(conferenciaStatusLabel('EM_CONFERENCIA')).toBe('Em Conferência');
    expect(conferenciaStatusLabel(null)).toBe('-');
    expect(conferenciaStatusTone('CONCLUIDA')).toBe('success');
    expect(conferenciaStatusTone(undefined)).toBe('neutral');
    expect(divergenciaStatusLabel('PENDENTE')).toBe('Pendente');
    expect(divergenciaStatusLabel(null)).toBe('-');
    expect(divergenciaStatusTone('APROVADA')).toBe('success');
    expect(divergenciaStatusTone(undefined)).toBe('neutral');
    expect(encaminhamentoLabel('ENTREGA_PARCIAL')).toBe('Entrega Parcial');
    expect(encaminhamentoLabel(null)).toBe('-');

    expect(ordemEntregaStatusLabel('AGUARDANDO_CARREGAMENTO')).toBe('Aguard. Carregamento');
    expect(ordemEntregaStatusLabel(null)).toBe('-');
    expect(ordemEntregaStatusTone('CARREGADA')).toBe('success');
    expect(ordemEntregaStatusTone(undefined)).toBe('neutral');
    expect(tipoDocumentoOrdemLabel('NFE')).toBe('NF-e');
    expect(tipoDocumentoOrdemLabel(null)).toBe('-');
    expect(cargaStatusLabel('EM_CARREGAMENTO')).toBe('Em Carregamento');
    expect(cargaStatusLabel(undefined)).toBe('-');
    expect(cargaStatusTone('CARREGADA')).toBe('success');
    expect(cargaStatusTone(null)).toBe('neutral');
    expect(paradaStatusLabel('EM_TRANSITO')).toBe('Em Trânsito');
    expect(paradaStatusLabel(null)).toBe('-');
    expect(paradaStatusTone('ENTREGUE')).toBe('success');
    expect(paradaStatusTone(undefined)).toBe('neutral');

    expect(etapaHistoricoLabel('CHEGADA_DESTINO')).toBe('Chegada ao Destino');
    expect(etapaHistoricoLabel(null)).toBe('-');
    expect(etapaHistoricoTone('ENTREGA_CONCLUIDA')).toBe('success');
    expect(etapaHistoricoTone(undefined)).toBe('neutral');
    expect(origemEventoLabel('MOBILE_MOTORISTA')).toBe('Mobile Motorista');
    expect(origemEventoLabel(null)).toBe('-');
    expect(tipoEntregaPodLabel('PARCIAL')).toBe('Entrega Parcial');
    expect(tipoEntregaPodLabel(null)).toBe('-');
    expect(tipoEntregaPodTone('INTEGRAL')).toBe('success');
    expect(tipoEntregaPodTone(undefined)).toBe('neutral');
    expect(notificacaoEventoLabel('ENTREGA_CONCLUIDA')).toBe('Entrega Concluída');
    expect(notificacaoEventoLabel(null)).toBe('-');
    expect(notificacaoCanalLabel('WHATSAPP')).toBe('WhatsApp');
    expect(notificacaoCanalLabel(null)).toBe('-');
    expect(notificacaoStatusLabel('IGNORADA_SEM_INTEGRACAO')).toBe('Ignorada (Sem Integração)');
    expect(notificacaoStatusLabel(null)).toBe('-');
    expect(notificacaoStatusTone('ENVIADA')).toBe('success');
    expect(notificacaoStatusTone(undefined)).toBe('neutral');

    expect(statusOcorrenciaLabel('EM_TRATAMENTO')).toBe('Em Tratamento');
    expect(statusOcorrenciaLabel(null)).toBe('-');
    expect(statusOcorrenciaTone('ABERTA')).toBe('danger');
    expect(statusOcorrenciaTone(undefined)).toBe('neutral');
    expect(encaminhamentoOcorrenciaLabel('RESOLVIDA_NO_LOCAL')).toBe('Resolvida no Local');
    expect(encaminhamentoOcorrenciaLabel(null)).toBe('-');
    expect(tipoOcorrenciaLabel('AVARIA_TRANSPORTE')).toBe('Avaria no Transporte');
    expect(tipoOcorrenciaLabel(null)).toBe('-');
    expect(statusRetornoLabel('AGUARDANDO_CONFERENCIA')).toBe('Aguardando Conferência');
    expect(statusRetornoLabel(null)).toBe('-');
    expect(statusRetornoTone('CONCLUIDO')).toBe('success');
    expect(statusRetornoTone(undefined)).toBe('neutral');
    expect(condicaoFisicaRetornoLabel('INTEGRO_COMERCIALIZAVEL')).toBe('Íntegro Comercializável');
    expect(condicaoFisicaRetornoLabel(null)).toBe('-');
    expect(acaoDestinoRetornoLabel('DEVOLVER_ESTOQUE')).toBe('Devolver ao Estoque Vendável');
    expect(acaoDestinoRetornoLabel(null)).toBe('-');
  });
});
