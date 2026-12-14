import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Component, DestroyRef, ElementRef, EnvironmentInjector, HostListener, OnInit, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { catchError, filter, map, of, startWith } from 'rxjs';
import { IonApp, IonSplitPane, IonMenu, IonHeader, IonToolbar, IonTitle, IonContent, IonList, IonItem, IonIcon, IonLabel, IonMenuToggle, IonButtons, IonButton, IonRouterOutlet, MenuController } from '@ionic/angular/standalone';

import { ApiTransportService } from './core/api/api-transport.service';
import { DEFAULT_HOME_ROUTE } from './core/app-variant';
import { AuthService } from './core/auth.service';
import { APEX_NAV_ITEMS, ApexNavItem } from './core/feature-menu.config';
import { FilialInfo } from './core/models';
import { SessionService } from './core/session.service';
import { SessionTimeoutService } from './core/session-timeout.service';
import { TenantFeatureService } from './core/tenant-feature.service';
import { DialogService } from './core/ui/dialog.service';
import { SidebarStateService } from './core/ui/sidebar-state.service';
import { ThemeService } from './core/ui/theme.service';
import { ToastService } from './core/ui/toast.service';
import { WorkspaceTabsService } from './core/workspace-tabs.service';
import { ApexLogoComponent } from './shared/ui/apex-logo/apex-logo.component';
import { ApexDialogHostComponent } from './shared/ui/dialog-host/apex-dialog-host.component';
import { ApexToastHostComponent } from './shared/ui/toast-host/apex-toast-host.component';
import { WorkspaceTabBarComponent } from './shared/ui/workspace-tab-bar/workspace-tab-bar.component';

export interface SidebarTooltipState {
  label: string;
  groupLabel: string;
  top: number;
  left: number;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [IonApp, IonSplitPane, IonMenu, IonHeader, IonToolbar, IonTitle, IonContent, IonList, IonItem, IonIcon, IonLabel, IonMenuToggle, IonButtons, IonButton, IonRouterOutlet, RouterLink, RouterLinkActive, ApexLogoComponent, ApexDialogHostComponent, ApexToastHostComponent, WorkspaceTabBarComponent],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css'
})
export class AppComponent implements OnInit {
  private readonly router = inject(Router);
  private readonly menu = inject(MenuController);
  private readonly sessionTimeout = inject(SessionTimeoutService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly document = inject(DOCUMENT);
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly environmentInjector = inject(EnvironmentInjector);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly auth = inject(AuthService, { optional: true });
  private readonly transport = inject(ApiTransportService, { optional: true });
  readonly dialog = inject(DialogService, { optional: true });
  readonly toast = inject(ToastService, { optional: true });
  readonly workspaceTabs = inject(WorkspaceTabsService);
  readonly session = inject(SessionService);
  readonly tenantFeatures = inject(TenantFeatureService);
  readonly theme = inject(ThemeService);
  readonly sidebar = inject(SidebarStateService);

  private readonly collapsedGroups = signal<ReadonlySet<string>>(new Set());
  readonly activeTooltip = signal<SidebarTooltipState | null>(null);
  readonly filiais = signal<FilialInfo[]>([]);
  readonly switchingFilial = signal(false);
  readonly activeFilialLabel = computed(() => {
    const id = this.session.activeFilialId?.();
    const nome = this.session.activeFilialNome?.();
    const cnpj = this.session.activeFilialCnpj?.();
    if (!id && !nome) {
      return null;
    }
    const base = nome || `Filial #${id}`;
    return cnpj ? `${base} (${this.formatCnpj(cnpj)})` : base;
  });
  private tooltipTimer: number | undefined;
  private menuClosedByNavigation = false;

  private readonly currentUrl = toSignal(
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects),
      startWith(this.router.url)
    ),
    { initialValue: '/' }
  );

  readonly isCommerce = computed(() => ['/store', '/cart', '/checkout'].some((path) => this.currentUrl().startsWith(path)));

  readonly platformLabel = computed(() => {
    if (globalThis.window?.apexDesktop?.isDesktop) {
      return 'Desktop';
    }
    const protocol = globalThis.location?.protocol ?? 'http:';
    if (protocol === 'app:') {
      return 'Desktop';
    }
    if (protocol === 'capacitor:' || protocol === 'ionic:') {
      return 'Mobile';
    }
    return 'Web';
  });

  readonly title = computed(() => {
    if (this.isCommerce() && this.tenantFeatures.isWhiteLabelB2C()) {
      return this.tenantFeatures.context().branding?.storefrontName ?? this.tenantFeatures.context().tenantName;
    }
    return this.isCommerce() ? 'Apex Store' : 'Apex Gestor';
  });

  readonly toggleAriaLabel = computed(() => {
    if (this.sidebar.isDrawerMode()) {
      return this.sidebar.mobileOpen() ? 'Fechar menu principal' : 'Abrir menu principal';
    }
    return this.sidebar.isCollapsed() ? 'Expandir barra lateral' : 'Recolher barra lateral';
  });

  readonly toggleAriaExpanded = computed(() =>
    this.sidebar.isDrawerMode() ? this.sidebar.mobileOpen() : !this.sidebar.isCollapsed()
  );

  readonly toggleIcon = computed(() => {
    if (this.sidebar.isDrawerMode()) {
      return 'menu-outline';
    }
    return this.sidebar.isCollapsed() ? 'chevron-forward-outline' : 'chevron-back-outline';
  });

  readonly visibleNavItems = computed(() => {
    const persona = this.session.persona();
    return APEX_NAV_ITEMS.filter((item) => {
      const audienceAllowed = item.audience === 'both' || item.audience === persona || (persona !== 'cliente' && item.audience === 'staff');
      const roleAllowed = this.session.hasAnyRole(item.allowedRoles);
      return audienceAllowed && roleAllowed && this.tenantFeatures.hasAll(item.requiredFeatures);
    });
  });

  readonly canOpenPdv = computed(() => this.visibleNavItems().some((item) => item.path === '/pos'));

  readonly visibleNavGroups = computed(() => {
    const labels: Record<NonNullable<ApexNavItem['group']>, string> = {
      principal: 'Principal',
      operacao: 'Operação',
      gestao: 'Gestão',
      logistica: 'Logística e Entregas',
      admin: 'Administração'
    };
    return (['principal', 'operacao', 'gestao', 'logistica', 'admin'] as const)
      .map((group) => ({
        group,
        label: labels[group],
        items: this.visibleNavItems().filter((item) => (item.group ?? 'operacao') === group)
      }))
      .filter((section) => section.items.length > 0);
  });

  constructor() {
    this.destroyRef.onDestroy(() => this.clearTooltipTimer());
    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((event) => {
        this.clearTooltip();
        if (!this.isCommerce()) {
          this.workspaceTabs.syncFromNavigation(event.urlAfterRedirects);
        }
        if (this.auth?.isAuthenticated?.() && this.filiais().length === 0) {
          this.loadFiliais();
        }
        if (this.sidebar.isDrawerMode() && typeof this.menu.close === 'function') {
          this.menuClosedByNavigation = true;
          void this.closeMenu();
        }
      });
  }

  ngOnInit(): void {
    this.tenantFeatures.refreshFromCache();
    this.sessionTimeout.start();
    if (this.auth?.isAuthenticated?.()) {
      void import('./core/license.service').then(({ LicenseService }) => {
        this.environmentInjector.get(LicenseService, null)?.loadEntitlement().pipe(catchError(() => of(null))).subscribe();
      });
      this.loadFiliais();
    }
    if (this.router.url && !this.isCommerce()) {
      this.workspaceTabs.syncFromNavigation(this.router.url);
    }
    if (DEFAULT_HOME_ROUTE !== '/' && this.router.url === '/') {
      this.router.navigateByUrl(DEFAULT_HOME_ROUTE, { replaceUrl: true });
    }
  }

  loadFiliais(): void {
    if (!this.transport) {
      return;
    }
    this.transport.list<FilialInfo>('/api/filiais/minhas')
      .pipe(catchError(() => of([] as FilialInfo[])))
      .subscribe((rows) => this.filiais.set(rows));
  }

  async onBranchSelected(event: Event): Promise<void> {
    const select = event.target as HTMLSelectElement | null;
    const nextFilialId = Number(select?.value ?? 0);
    const currentFilialId = this.session.activeFilialId?.();
    if (!nextFilialId || nextFilialId === currentFilialId || !this.auth || this.switchingFilial()) {
      return;
    }

    const { PdvDraftStateService } = await import('./core/pdv-draft-state.service');
    const pdvDraft = this.environmentInjector.get(PdvDraftStateService, null);
    if (this.workspaceTabs.dirtyTabsCount() > 0 || pdvDraft?.hasDirtyDraft()) {
      const ok = this.dialog
        ? await this.dialog.confirm({
            title: 'Trocar de filial?',
            message: 'Você possui abas com operações ou rascunho de PDV pendentes. Ao trocar de filial, os dados exibidos serão recarregados no contexto da nova filial e seu CNPJ.',
            confirmLabel: 'Trocar filial',
            cancelLabel: 'Manter filial atual',
            tone: 'warning'
          })
        : true;
      if (!ok) {
        if (select && currentFilialId) {
          select.value = String(currentFilialId);
        }
        return;
      }
    }

    this.switchingFilial.set(true);
    this.auth.trocarFilial(nextFilialId)
      .pipe(catchError((err) => {
        this.toast?.danger(err?.error?.detail || 'Não foi possível trocar a filial ativa.');
        if (select && currentFilialId) {
          select.value = String(currentFilialId);
        }
        return of(null);
      }))
      .subscribe((res) => {
        this.switchingFilial.set(false);
        if (!res) {
          return;
        }
        this.toast?.success(`Contexto alterado para ${res.filialNome || 'Filial #' + nextFilialId}.`);
        const currentUrl = this.router.url || DEFAULT_HOME_ROUTE || '/';
        this.workspaceTabs.syncFromNavigation(currentUrl);
        if (currentUrl !== '/') {
          void this.router.navigateByUrl('/', { skipLocationChange: true }).then(() => {
            void this.router.navigateByUrl(currentUrl);
          });
        }
      });
  }

  formatCnpj(cnpj: string | undefined | null): string {
    const digits = String(cnpj ?? '').replace(/\D/g, '');
    if (digits.length !== 14) {
      return cnpj ?? '';
    }
    return `${digits.slice(0, 2)}.${digits.slice(2, 5)}.${digits.slice(5, 8)}/${digits.slice(8, 12)}-${digits.slice(12)}`;
  }

  @HostListener('window:keydown', ['$event'])
  handleGlobalKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      this.clearTooltip();
      if (this.sidebar.isDrawerMode() && this.sidebar.mobileOpen()) {
        this.menuClosedByNavigation = false;
        void this.closeMenu();
      }
      return;
    }

    if ((event.ctrlKey || event.metaKey) && !event.altKey && !event.shiftKey && event.key.toLowerCase() === 'b') {
      if (this.isEditableTarget(event.target)) {
        return;
      }
      event.preventDefault();
      void this.toggleSidebar();
    }
  }

  async toggleSidebar(): Promise<void> {
    this.clearTooltip();
    if (this.sidebar.isDrawerMode()) {
      this.menuClosedByNavigation = false;
      if (typeof this.menu.toggle === 'function') {
        await this.menu.toggle('main-menu');
      } else {
        this.sidebar.toggle();
      }
      return;
    }
    this.sidebar.toggle();
  }

  toggleNavGroup(group: string): void {
    if (this.sidebar.isCollapsed()) {
      return;
    }
    this.collapsedGroups.update((current) => {
      const next = new Set(current);
      if (next.has(group)) {
        next.delete(group);
      } else {
        next.add(group);
      }
      return next;
    });
  }

  isGroupExpanded(group: string): boolean {
    return this.sidebar.isCollapsed() || !this.collapsedGroups().has(group);
  }

  onMenuDidOpen(): void {
    this.sidebar.setMobileOpen(true);
    if (!this.isBrowser || !this.sidebar.isDrawerMode()) {
      return;
    }
    queueMicrotask(() => {
      const host = this.elementRef.nativeElement as HTMLElement;
      const firstInteractive = host.querySelector('ion-menu ion-item, ion-menu a') as HTMLElement | null;
      firstInteractive?.focus();
    });
  }

  onMenuDidClose(): void {
    this.sidebar.setMobileOpen(false);
    const shouldRestoreFocus = !this.menuClosedByNavigation && this.sidebar.isDrawerMode();
    this.menuClosedByNavigation = false;
    if (!this.isBrowser || !shouldRestoreFocus) {
      return;
    }
    queueMicrotask(() => {
      const host = this.elementRef.nativeElement as HTMLElement;
      const toggleBtn = host.querySelector('.sidebar-toggle-btn') as HTMLElement | null;
      toggleBtn?.focus();
    });
  }

  async onNavItemClick(): Promise<void> {
    this.clearTooltip();
    this.sidebar.collapseTransientMenus();
    if (!this.sidebar.isDrawerMode()) {
      return;
    }
    this.menuClosedByNavigation = true;
    await this.closeMenu();
  }

  async closeMenu(): Promise<void> {
    await this.menu.close('main-menu');
  }

  showItemTooltip(event: Event, label: string, groupLabel: string, immediate = false): void {
    if (!this.sidebar.isCollapsed()) {
      return;
    }
    if (!immediate && !this.sidebar.canHoverTooltips()) {
      return;
    }
    const target = event.currentTarget as HTMLElement | null;
    if (!target || typeof target.getBoundingClientRect !== 'function') {
      return;
    }
    this.clearTooltipTimer();
    const updatePosition = (): void => {
      const rect = target.getBoundingClientRect();
      const viewportHeight = globalThis.window?.innerHeight ?? 768;
      const clampedTop = Math.max(16, Math.min(rect.top + rect.height / 2, viewportHeight - 28));
      this.activeTooltip.set({
        label,
        groupLabel,
        top: clampedTop,
        left: rect.right + 10
      });
    };

    if (immediate) {
      updatePosition();
      return;
    }
    this.tooltipTimer = globalThis.window.setTimeout(updatePosition, 110);
  }

  clearTooltip(): void {
    this.clearTooltipTimer();
    this.activeTooltip.set(null);
  }

  private clearTooltipTimer(): void {
    if (this.tooltipTimer !== undefined) {
      globalThis.window?.clearTimeout(this.tooltipTimer);
      this.tooltipTimer = undefined;
    }
  }

  private isEditableTarget(target: EventTarget | null): boolean {
    const element = (target as HTMLElement | null) ?? (this.document?.activeElement as HTMLElement | null);
    if (!element) {
      return false;
    }
    const tag = element.tagName?.toLowerCase();
    if (tag === 'input' || tag === 'textarea' || tag === 'select' || tag === 'ion-input' || tag === 'ion-textarea') {
      return true;
    }
    return element.isContentEditable || Boolean(element.closest('[contenteditable="true"], ion-input, ion-textarea, ion-searchbar'));
  }
}
