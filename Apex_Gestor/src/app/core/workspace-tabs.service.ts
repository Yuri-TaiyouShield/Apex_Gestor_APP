import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Subject } from 'rxjs';

import { DEFAULT_HOME_ROUTE } from './app-variant';
import { APEX_NAV_ITEMS } from './feature-menu.config';
import { PdvDraftStateService } from './pdv-draft-state.service';
import { DialogService } from './ui/dialog.service';
import { WorkspaceTabStateService } from './workspace-tab-state.service';

export interface WorkspaceTab {
  id: string;
  url: string;
  routePath: string;
  title: string;
  icon: string;
  dirty: boolean;
  closable: boolean;
  parentTabId?: string;
  lastVisitedAt: number;
}

export interface WorkspaceEntityMutationEvent {
  entity: 'clients' | 'products' | 'suppliers' | string;
  detail?: unknown;
  sourceTabId?: string | null;
}

const EXCLUDED_PATH_PREFIXES = ['/login', '/store', '/cart', '/checkout'];

@Injectable({ providedIn: 'root' })
export class WorkspaceTabsService {
  private readonly router = inject(Router);
  private readonly dialog = inject(DialogService);
  private readonly pdvDraft = inject(PdvDraftStateService);
  private readonly tabState = inject(WorkspaceTabStateService);

  readonly tabs = signal<WorkspaceTab[]>([]);
  readonly activeTabId = signal<string | null>(null);
  readonly activeTab = computed(() => {
    const id = this.activeTabId();
    return this.tabs().find((tab) => tab.id === id) ?? null;
  });
  readonly dirtyTabsCount = computed(() => this.tabs().filter((tab) => tab.dirty).length);

  private readonly entityMutatedSubject = new Subject<WorkspaceEntityMutationEvent>();
  readonly entityMutated$ = this.entityMutatedSubject.asObservable();

  constructor() {
    window.addEventListener('apex-auth-cleared', () => this.resetAll());
    window.addEventListener('apex-filial-changed', () => this.resetAll());
  }

  syncFromNavigation(rawUrl: string): WorkspaceTab | null {
    const normalizedUrl = this.normalizeUrl(rawUrl);
    const routePath = this.extractRoutePath(normalizedUrl);
    if (this.isExcludedPath(routePath)) {
      return null;
    }

    const existing = this.tabs().find((tab) => tab.url === normalizedUrl);
    if (existing) {
      this.tabs.update((list) =>
        list.map((tab) => (tab.id === existing.id ? { ...tab, lastVisitedAt: Date.now() } : tab))
      );
      this.activeTabId.set(existing.id);
      return existing;
    }

    const meta = this.resolveTabMeta(routePath);
    const tabId = this.buildTabId(normalizedUrl);
    const sourceTab = this.extractQueryParam(rawUrl, 'sourceTab');
    const created: WorkspaceTab = {
      id: tabId,
      url: normalizedUrl,
      routePath,
      title: meta.title,
      icon: meta.icon,
      dirty: false,
      closable: this.tabs().length > 0 || routePath !== (DEFAULT_HOME_ROUTE || '/'),
      parentTabId: sourceTab ?? undefined,
      lastVisitedAt: Date.now()
    };

    this.tabs.update((list) => [...list, created]);
    this.activeTabId.set(created.id);
    return created;
  }

  openTab(url: string, options: { title?: string; icon?: string; fromCurrentAsParent?: boolean } = {}): WorkspaceTab {
    const normalizedUrl = this.normalizeUrl(url);
    const routePath = this.extractRoutePath(normalizedUrl);
    const existing = this.tabs().find((tab) => tab.url === normalizedUrl);
    const parentTabId = options.fromCurrentAsParent ? (this.activeTabId() ?? undefined) : existing?.parentTabId;

    if (existing) {
      this.tabs.update((list) =>
        list.map((tab) =>
          tab.id === existing.id
            ? {
                ...tab,
                title: options.title ?? tab.title,
                icon: options.icon ?? tab.icon,
                parentTabId: parentTabId ?? tab.parentTabId,
                lastVisitedAt: Date.now()
              }
            : tab
        )
      );
      this.activeTabId.set(existing.id);
      void this.router.navigateByUrl(existing.url);
      return existing;
    }

    const meta = this.resolveTabMeta(routePath);
    const tab: WorkspaceTab = {
      id: this.buildTabId(normalizedUrl),
      url: normalizedUrl,
      routePath,
      title: options.title ?? meta.title,
      icon: options.icon ?? meta.icon,
      dirty: false,
      closable: true,
      parentTabId,
      lastVisitedAt: Date.now()
    };
    this.tabs.update((list) => [...list, tab]);
    this.activeTabId.set(tab.id);
    void this.router.navigateByUrl(normalizedUrl);
    return tab;
  }

  openChildTab(path: string, queryParams: Record<string, string | number> = {}, meta?: { title?: string; icon?: string }): void {
    const sourceTabId = this.activeTabId();
    const params = new URLSearchParams();
    if (sourceTabId) {
      params.set('sourceTab', sourceTabId);
    }
    for (const [k, v] of Object.entries(queryParams)) {
      params.set(k, String(v));
    }
    const qs = params.toString();
    const targetUrl = qs ? `${path}?${qs}` : path;
    this.openTab(targetUrl, {
      title: meta?.title,
      icon: meta?.icon,
      fromCurrentAsParent: true
    });
  }

  activateTab(tabId: string): void {
    const target = this.tabs().find((tab) => tab.id === tabId);
    if (!target) {
      return;
    }
    this.activeTabId.set(target.id);
    this.tabs.update((list) =>
      list.map((tab) => (tab.id === target.id ? { ...tab, lastVisitedAt: Date.now() } : tab))
    );
    void this.router.navigateByUrl(target.url);
  }

  setTabDirtyByPath(routePath: string, dirty: boolean): void {
    const cleanPath = this.extractRoutePath(routePath);
    this.tabs.update((list) =>
      list.map((tab) => (tab.routePath === cleanPath ? { ...tab, dirty } : tab))
    );
  }

  setTabDirty(tabId: string, dirty: boolean): void {
    this.tabs.update((list) =>
      list.map((tab) => (tab.id === tabId ? { ...tab, dirty } : tab))
    );
  }

  async closeTab(tabId: string, force = false): Promise<boolean> {
    const currentList = this.tabs();
    const index = currentList.findIndex((tab) => tab.id === tabId);
    if (index < 0) {
      return false;
    }
    const target = currentList[index];
    if (!force && target.dirty) {
      const confirmed = await this.dialog.confirm({
        title: `Fechar aba "${target.title}"?`,
        message: 'Existem alterações não salvas nesta aba. Se fechar agora, os dados pendentes podem ser perdidos.',
        confirmLabel: 'Fechar aba',
        cancelLabel: 'Continuar na aba',
        tone: 'warning'
      });
      if (!confirmed) {
        return false;
      }
    }

    const remaining = currentList.filter((tab) => tab.id !== tabId);
    this.tabs.set(remaining);
    this.tabState.clearState(target.routePath);
    if (target.routePath === '/pos') {
      this.pdvDraft.clearDraft();
    }

    if (this.activeTabId() === tabId) {
      const parent = target.parentTabId ? remaining.find((tab) => tab.id === target.parentTabId) : undefined;
      const fallback = parent ?? remaining[Math.max(0, index - 1)] ?? remaining[0];
      if (fallback) {
        this.activeTabId.set(fallback.id);
        void this.router.navigateByUrl(fallback.url);
      } else {
        this.activeTabId.set(null);
        void this.router.navigateByUrl(DEFAULT_HOME_ROUTE || '/');
      }
    }
    return true;
  }

  notifyEntityMutated(entity: WorkspaceEntityMutationEvent['entity'], detail?: unknown, sourceTabId?: string | null): void {
    this.entityMutatedSubject.next({ entity, detail, sourceTabId });
  }

  completeChildTabAndReturn(
    sourceTabId: string | null,
    entity: WorkspaceEntityMutationEvent['entity'],
    detail?: unknown
  ): boolean {
    const currentId = this.activeTabId();
    this.notifyEntityMutated(entity, detail, sourceTabId);
    const parent = sourceTabId ? this.tabs().find((tab) => tab.id === sourceTabId) : undefined;
    if (!parent) {
      return false;
    }
    if (currentId && currentId !== parent.id) {
      this.tabs.update((list) => list.filter((tab) => tab.id !== currentId));
    }
    this.activeTabId.set(parent.id);
    void this.router.navigateByUrl(parent.url);
    return true;
  }

  resetAll(): void {
    this.tabs.set([]);
    this.activeTabId.set(null);
  }

  private resolveTabMeta(routePath: string): { title: string; icon: string } {
    const exactNav = APEX_NAV_ITEMS.find((item) => item.path === routePath);
    if (exactNav) {
      return { title: exactNav.label, icon: exactNav.icon };
    }
    if (routePath.startsWith('/clients/new')) {
      return { title: 'Novo cliente', icon: 'people-outline' };
    }
    if (routePath.startsWith('/clients/') && routePath.endsWith('/edit')) {
      return { title: 'Editar cliente', icon: 'people-outline' };
    }
    if (routePath.startsWith('/clients/')) {
      return { title: 'Detalhes do cliente', icon: 'people-outline' };
    }
    if (routePath.startsWith('/products/new')) {
      return { title: 'Novo produto', icon: 'cube-outline' };
    }
    if (routePath.startsWith('/products/')) {
      return { title: 'Produto', icon: 'cube-outline' };
    }
    if (routePath.startsWith('/suppliers')) {
      return { title: 'Fornecedores', icon: 'business-outline' };
    }
    if (routePath.startsWith('/pos')) {
      return { title: 'PDV', icon: 'cart-outline' };
    }
    if (routePath.startsWith('/cashier')) {
      return { title: 'Caixa', icon: 'cash-outline' };
    }
    if (routePath.startsWith('/sales-history')) {
      return { title: 'Histórico de Vendas', icon: 'receipt-outline' };
    }
    if (routePath.startsWith('/invoice-entry')) {
      return { title: 'Entrada de NF-e', icon: 'document-text-outline' };
    }
    if (routePath.startsWith('/settings')) {
      return { title: 'Configurações', icon: 'settings-outline' };
    }
    if (routePath === '/' || routePath === '') {
      return { title: 'Dashboard', icon: 'bar-chart-outline' };
    }
    return { title: routePath.replace(/^\//, '').replace(/-/g, ' ') || 'Aba', icon: 'layers-outline' };
  }

  private isExcludedPath(routePath: string): boolean {
    return EXCLUDED_PATH_PREFIXES.some((prefix) => routePath === prefix || routePath.startsWith(`${prefix}/`));
  }

  private normalizeUrl(rawUrl: string): string {
    const trimmed = (rawUrl || '/').trim() || '/';
    return trimmed.startsWith('/') ? trimmed : `/${trimmed}`;
  }

  private extractRoutePath(url: string): string {
    return (url.split('?')[0] ?? '/').split('#')[0] || '/';
  }

  private extractQueryParam(rawUrl: string, key: string): string | null {
    const idx = rawUrl.indexOf('?');
    if (idx < 0) {
      return null;
    }
    const qs = rawUrl.slice(idx + 1).split('#')[0] ?? '';
    return new URLSearchParams(qs).get(key);
  }

  private buildTabId(url: string): string {
    return `tab:${url}`;
  }
}
