import { addIcons } from 'ionicons';
import {
  barChartOutline,
  businessOutline,
  calendarOutline,
  carOutline,
  cardOutline,
  cartOutline,
  cashOutline,
  chevronBackOutline,
  chevronForwardOutline,
  clipboardOutline,
  closeOutline,
  constructOutline,
  cubeOutline,
  documentTextOutline,
  layersOutline,
  logOutOutline,
  mapOutline,
  menuOutline,
  moonOutline,
  peopleOutline,
  personCircleOutline,
  pieChartOutline,
  receiptOutline,
  settingsOutline,
  shieldCheckmarkOutline,
  storefrontOutline,
  sunnyOutline,
  trendingUpOutline,
  warningOutline
} from 'ionicons/icons';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, NavigationEnd, Router } from '@angular/router';
import { MenuController } from '@ionic/angular/standalone';
import { Subject, of, throwError } from 'rxjs';

import { AppComponent } from './app.component';
import { ApiTransportService } from './core/api/api-transport.service';
import { AuthService } from './core/auth.service';
import { SessionService } from './core/session.service';
import { SessionTimeoutService } from './core/session-timeout.service';
import { TenantFeatureService } from './core/tenant-feature.service';
import { Persona } from './core/models';

describe('AppComponent shell', () => {
  let events: Subject<NavigationEnd>;
  let whiteLabel: boolean;
  let persona: Persona;
  let session: {
    persona: jasmine.Spy<() => Persona>;
    hasAnyRole: jasmine.Spy<(roles?: readonly string[]) => boolean>;
    roleLabel: jasmine.Spy<() => string>;
    accessIssue: jasmine.Spy<() => string | null>;
    setAccessIssue: jasmine.Spy<(issue: string | null) => void>;
  };
  let tenantFeatures: {
    refreshFromCache: jasmine.Spy;
    isWhiteLabelB2C: jasmine.Spy<() => boolean>;
    context: () => { tenantName: string; subscriptionTier?: string; branding: { storefrontName?: string } | null };
    hasAll: jasmine.Spy<() => boolean>;
  };
  let sessionTimeout: { start: jasmine.Spy };
  let menu: { close: jasmine.Spy; toggle: jasmine.Spy };
  let routerMock: { events: Subject<NavigationEnd>; url: string; createUrlTree: jasmine.Spy; serializeUrl: jasmine.Spy; navigateByUrl: jasmine.Spy };
  let fixture: ComponentFixture<AppComponent>;

  beforeAll(() => {
    addIcons({
      'bar-chart-outline': barChartOutline,
      'business-outline': businessOutline,
      'calendar-outline': calendarOutline,
      'car-outline': carOutline,
      'card-outline': cardOutline,
      'cart-outline': cartOutline,
      'cash-outline': cashOutline,
      'chevron-back-outline': chevronBackOutline,
      'chevron-forward-outline': chevronForwardOutline,
      'clipboard-outline': clipboardOutline,
      'close-outline': closeOutline,
      'construct-outline': constructOutline,
      'cube-outline': cubeOutline,
      'document-text-outline': documentTextOutline,
      'layers-outline': layersOutline,
      'log-out-outline': logOutOutline,
      'map-outline': mapOutline,
      'menu-outline': menuOutline,
      'moon-outline': moonOutline,
      'people-outline': peopleOutline,
      'person-circle-outline': personCircleOutline,
      'pie-chart-outline': pieChartOutline,
      'receipt-outline': receiptOutline,
      'settings-outline': settingsOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline,
      'storefront-outline': storefrontOutline,
      'sunny-outline': sunnyOutline,
      'trending-up-outline': trendingUpOutline,
      'warning-outline': warningOutline
    });
  });

  beforeEach(() => {
    events = new Subject<NavigationEnd>();
    whiteLabel = false;
    persona = 'gerente';
    routerMock = {
      events,
      url: '/',
      createUrlTree: jasmine.createSpy('createUrlTree').and.returnValue({}),
      serializeUrl: jasmine.createSpy('serializeUrl').and.returnValue('/mock'),
      navigateByUrl: jasmine.createSpy('navigateByUrl').and.resolveTo(true)
    };

    session = {
      persona: jasmine.createSpy('persona').and.callFake(() => persona),
      hasAnyRole: jasmine.createSpy('hasAnyRole').and.returnValue(true),
      roleLabel: jasmine.createSpy('roleLabel').and.returnValue('Gerente'),
      accessIssue: jasmine.createSpy('accessIssue').and.returnValue(null),
      setAccessIssue: jasmine.createSpy('setAccessIssue')
    };
    tenantFeatures = {
      refreshFromCache: jasmine.createSpy('refreshFromCache'),
      isWhiteLabelB2C: jasmine.createSpy('isWhiteLabelB2C').and.callFake(() => whiteLabel),
      context: jasmine.createSpy('context').and.callFake(() => ({
        tenantName: 'HML Retail',
        subscriptionTier: 'Growth',
        branding: whiteLabel ? { storefrontName: 'B2C Storefront' } : null
      })),
      hasAll: jasmine.createSpy('hasAll').and.returnValue(true)
    };
    sessionTimeout = { start: jasmine.createSpy('start') };
    menu = {
      close: jasmine.createSpy('close').and.resolveTo(),
      toggle: jasmine.createSpy('toggle').and.resolveTo(true)
    };

    TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        { provide: ActivatedRoute, useValue: {} },
        { provide: Router, useValue: routerMock },
        { provide: MenuController, useValue: menu },
        { provide: ApiTransportService, useValue: { list: () => of([]) } },
        { provide: AuthService, useValue: { isAuthenticated: () => false } },
        { provide: SessionService, useValue: session },
        { provide: SessionTimeoutService, useValue: sessionTimeout },
        { provide: TenantFeatureService, useValue: tenantFeatures }
      ]
    });
    fixture = TestBed.createComponent(AppComponent);
  });

  afterEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
    document.documentElement.removeAttribute('data-density');
    document.documentElement.classList.remove('ion-palette-dark');
  });

  it('exibe Apex Gestor e renderiza o logotipo vetorial com anéis, esferas e letra A para o quadro de funcionários fora do comércio', () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.title()).toBe('Apex Gestor');
    expect(fixture.componentInstance.isCommerce()).toBeFalse();

    const host = fixture.nativeElement as HTMLElement;
    const logoSvg = host.querySelector('.brand-mark app-apex-logo svg.apex-logo-svg');
    expect(logoSvg).not.toBeNull();
    expect(host.querySelectorAll('.brand-mark app-apex-logo circle.apex-logo-orb').length).toBe(5);
  });

  it('troca o título para a loja white-label em rotas de comércio B2C', () => {
    whiteLabel = true;

    events.next(new NavigationEnd(2, '/store', '/store'));

    expect(fixture.componentInstance.isCommerce()).toBeTrue();
    expect(fixture.componentInstance.title()).toBe('B2C Storefront');
  });

  it('usa Apex Store em rotas de comércio sem white-label', () => {
    events.next(new NavigationEnd(3, '/cart', '/cart'));

    expect(fixture.componentInstance.title()).toBe('Apex Store');
  });

  it('declara plataforma web em execução no navegador', () => {
    expect(fixture.componentInstance.platformLabel()).toBe('Web');
  });

  it('declara plataforma Desktop quando a bridge apexDesktop está ativa', () => {
    (window as unknown as { apexDesktop?: { isDesktop: boolean } }).apexDesktop = { isDesktop: true };
    try {
      expect(fixture.componentInstance.platformLabel()).toBe('Desktop');
    } finally {
      delete (window as unknown as { apexDesktop?: unknown }).apexDesktop;
    }
  });

  it('usa tenantName como fallback quando branding não possui storefrontName', () => {
    whiteLabel = true;
    tenantFeatures.context = jasmine.createSpy('context').and.returnValue({
      tenantName: 'Fallback Tenant Name',
      branding: {} as { storefrontName: string }
    });
    events.next(new NavigationEnd(4, '/store', '/store'));

    expect(fixture.componentInstance.isCommerce()).toBeTrue();
    expect(fixture.componentInstance.title()).toBe('Fallback Tenant Name');
  });

  it('libera o PDV para o quadro de funcionários com permissão', () => {
    persona = 'gerente';
    session.hasAnyRole.and.returnValue(true);

    expect(fixture.componentInstance.canOpenPdv()).toBeTrue();
  });

  it('esconde o PDV do cliente B2C mesmo com papéis técnicos válidos', () => {
    persona = 'cliente';
    session.hasAnyRole.and.returnValue(true);

    expect(fixture.componentInstance.canOpenPdv()).toBeFalse();
  });

  it('agrupa itens visíveis em seções com rótulo operacional', () => {
    persona = 'gerente';
    session.hasAnyRole.and.returnValue(true);

    const groups = fixture.componentInstance.visibleNavGroups();

    expect(groups.map((section) => section.label)).toEqual(['Principal', 'Operação', 'Gestão', 'Logística e Entregas', 'Administração']);
    expect(groups[0]?.items.map((item) => item.path)).toEqual(jasmine.arrayContaining(['/', '/pos', '/cashier']));
  });

  it('remapeia item com papéis proibidos para pessoa sem permissão', () => {
    persona = 'vendedor';
    session.hasAnyRole.and.callFake((roles?: readonly string[]) =>
      !roles || (roles as readonly string[]).includes('ROLE_VENDEDOR'));

    const visible = fixture.componentInstance.visibleNavItems().map((item) => item.path);

    expect(visible).toContain('/pos');
    expect(visible).not.toContain('/cashier');
    expect(visible).not.toContain('/finance-operations');
  });

  it('inicializa o shell recarregando licença e timer de inatividade', () => {
    fixture.componentInstance.ngOnInit();

    expect(tenantFeatures.refreshFromCache).toHaveBeenCalledOnceWith();
    expect(sessionTimeout.start).toHaveBeenCalledOnceWith();
  });

  it('fecha o menu lateral pelo controlador do Ionic', async () => {
    await fixture.componentInstance.closeMenu();

    expect(menu.close).toHaveBeenCalledOnceWith('main-menu');
  });

  it('alterna tema global claro/escuro pelo botão de alternância no shell', () => {
    fixture.detectChanges();
    const initialDark = fixture.componentInstance.theme.isDark();

    fixture.componentInstance.theme.toggleLightDark();
    fixture.detectChanges();

    expect(fixture.componentInstance.theme.isDark()).toBe(!initialDark);
    expect(document.documentElement.getAttribute('data-theme')).toBe(initialDark ? 'premium-light' : 'dark-executive');
  });

  it('recolhe e expande a sidebar preservando rótulos acessíveis e estado aria-expanded', async () => {
    fixture.componentInstance.sidebar.viewportTier.set('desktop');
    fixture.componentInstance.sidebar.setDesktopCollapsed(false);
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    const toggleBtn = host.querySelector('.sidebar-toggle-btn') as HTMLElement;
    expect(toggleBtn.getAttribute('aria-expanded')).toBe('true');

    await fixture.componentInstance.toggleSidebar();
    fixture.detectChanges();

    expect(fixture.componentInstance.sidebar.isCollapsed()).toBeTrue();
    expect(toggleBtn.getAttribute('aria-expanded')).toBe('false');
    const labels = Array.from(host.querySelectorAll('ion-menu ion-item ion-label'));
    expect(labels.length).toBeGreaterThan(0);
    expect(labels.every((el) => el.classList.contains('apex-sr-only'))).toBeTrue();
  });

  it('responde ao atalho Ctrl+B fora de inputs e ignora quando o foco está em campo editável', () => {
    fixture.componentInstance.sidebar.viewportTier.set('desktop');
    fixture.componentInstance.sidebar.setDesktopCollapsed(false);
    fixture.detectChanges();

    const inputEl = document.createElement('input');
    const ignoredEvent = new KeyboardEvent('keydown', { key: 'b', ctrlKey: true, cancelable: true });
    Object.defineProperty(ignoredEvent, 'target', { value: inputEl });
    fixture.componentInstance.handleGlobalKeydown(ignoredEvent);
    expect(fixture.componentInstance.sidebar.isCollapsed()).toBeFalse();

    const triggerEvent = new KeyboardEvent('keydown', { key: 'b', ctrlKey: true, cancelable: true });
    Object.defineProperty(triggerEvent, 'target', { value: document.body });
    fixture.componentInstance.handleGlobalKeydown(triggerEvent);
    expect(fixture.componentInstance.sidebar.isCollapsed()).toBeTrue();
  });

  it('permite expandir e recolher grupos de submenus na sidebar expandida', () => {
    fixture.componentInstance.sidebar.viewportTier.set('desktop');
    fixture.componentInstance.sidebar.setDesktopCollapsed(false);
    fixture.detectChanges();

    expect(fixture.componentInstance.isGroupExpanded('gestao')).toBeTrue();
    fixture.componentInstance.toggleNavGroup('gestao');
    fixture.detectChanges();
    expect(fixture.componentInstance.isGroupExpanded('gestao')).toBeFalse();

    fixture.componentInstance.toggleNavGroup('gestao');
    expect(fixture.componentInstance.isGroupExpanded('gestao')).toBeTrue();
  });

  it('aplica inert no conteúdo principal quando drawer mobile está aberto e fecha no Escape', () => {
    fixture.componentInstance.sidebar.viewportTier.set('desktop');
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('ion-menu ion-header')).toBeNull();

    fixture.componentInstance.sidebar.viewportTier.set('mobile');
    fixture.detectChanges();
    expect(host.querySelector('ion-menu ion-header [aria-label="Fechar menu"]')).not.toBeNull();

    const mainContent = host.querySelector('#main-content') as HTMLElement;
    expect(mainContent.hasAttribute('inert')).toBeFalse();

    fixture.componentInstance.onMenuDidOpen();
    fixture.detectChanges();
    expect(fixture.componentInstance.sidebar.mobileOpen()).toBeTrue();
    expect(mainContent.hasAttribute('inert')).toBeTrue();

    fixture.componentInstance.handleGlobalKeydown(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(menu.close).toHaveBeenCalledWith('main-menu');

    fixture.componentInstance.onMenuDidClose();
    fixture.detectChanges();
    expect(fixture.componentInstance.sidebar.mobileOpen()).toBeFalse();
    expect(mainContent.hasAttribute('inert')).toBeFalse();
  });

  it('exibe e limpa tooltip flutuante acessível via teclado quando recolhida', () => {
    fixture.componentInstance.sidebar.viewportTier.set('desktop');
    fixture.componentInstance.sidebar.setDesktopCollapsed(true);
    fixture.detectChanges();

    const btn = document.createElement('button');
    spyOn(btn, 'getBoundingClientRect').and.returnValue({
      top: 100,
      right: 76,
      bottom: 138,
      left: 0,
      width: 76,
      height: 38,
      x: 0,
      y: 100,
      toJSON: () => ({})
    });

    fixture.componentInstance.showItemTooltip({ currentTarget: btn } as unknown as Event, 'Clientes CRM', 'Operação', true);
    fixture.detectChanges();

    const tooltip = (fixture.nativeElement as HTMLElement).querySelector('.sidebar-tooltip');
    expect(tooltip).not.toBeNull();
    expect(tooltip?.getAttribute('aria-hidden')).toBe('true');
    expect(tooltip?.textContent).toContain('Clientes CRM');

    fixture.componentInstance.clearTooltip();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('.sidebar-tooltip')).toBeNull();
  });

  it('cobre formatCnpj, toggleNavGroup recolhido, onNavItemClick, editable target e troca de filial', async () => {
    const cmp = fixture.componentInstance;
    expect(cmp.formatCnpj('11222333000181')).toBe('11.222.333/0001-81');
    expect(cmp.formatCnpj('123')).toBe('123');
    expect(cmp.formatCnpj(null)).toBe('');

    cmp.sidebar.viewportTier.set('desktop');
    cmp.sidebar.setDesktopCollapsed(true);
    cmp.toggleNavGroup('gestao');
    expect(cmp.isGroupExpanded('gestao')).toBeTrue();

    await cmp.onNavItemClick();
    expect(menu.close).not.toHaveBeenCalled();

    cmp.sidebar.viewportTier.set('mobile');
    await cmp.onNavItemClick();
    expect(menu.close).toHaveBeenCalledWith('main-menu');

    // Ctrl+B inside editable target does not toggle sidebar
    cmp.sidebar.viewportTier.set('desktop');
    cmp.sidebar.setDesktopCollapsed(false);
    const inputEl = document.createElement('input');
    const editableEvt = new KeyboardEvent('keydown', { key: 'b', ctrlKey: true });
    Object.defineProperty(editableEvt, 'target', { value: inputEl });
    cmp.handleGlobalKeydown(editableEvt);
    expect(cmp.sidebar.isCollapsed()).toBeFalse();

    // showItemTooltip when not collapsed / null target
    cmp.showItemTooltip({ currentTarget: null } as unknown as Event, 'X', 'Y');
    cmp.sidebar.setDesktopCollapsed(true);
    cmp.showItemTooltip({ currentTarget: null } as unknown as Event, 'X', 'Y');
    expect(cmp.activeTooltip()).toBeNull();

    // onBranchSelected guards & trocarFilial call
    Object.assign(session, { activeEmpresaId: () => 1, activeFilialId: () => 1 });
    const fakeSelect = { value: '0' } as unknown as HTMLSelectElement;
    await cmp.onBranchSelected({ target: fakeSelect } as unknown as Event);

    // authenticated branch switch via spy on injected auth
    const authSvc = TestBed.inject(AuthService) as unknown as {
      user?: () => { usuarioId: number; login: string };
      trocarFilial?: jasmine.Spy;
    };
    authSvc.user = () => ({ usuarioId: 1, login: 'qa' });
    authSvc.trocarFilial = jasmine.createSpy('trocarFilial').and.returnValue(of({ filialNome: 'Filial Sul' }));
    routerMock.url = '/products';
    await cmp.onBranchSelected({ target: { value: '2' } as unknown as HTMLSelectElement } as unknown as Event);
    expect(authSvc.trocarFilial).toHaveBeenCalledWith(2);

    authSvc.trocarFilial.and.returnValue(throwError(() => ({ error: { detail: 'Filial invalida' } })));
    await cmp.onBranchSelected({ target: { value: '3' } as unknown as HTMLSelectElement } as unknown as Event);
    expect(cmp.switchingFilial()).toBeFalse();
  });
});
