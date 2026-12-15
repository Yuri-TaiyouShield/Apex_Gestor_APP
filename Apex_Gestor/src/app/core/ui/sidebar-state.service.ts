import { isPlatformBrowser } from '@angular/common';
import { DestroyRef, Injectable, PLATFORM_ID, computed, effect, inject, signal } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

import { APP_VARIANT } from '../app-variant';
import { AuthService } from '../auth.service';

export type ApexViewportTier = 'desktop' | 'tablet' | 'mobile';

const DESKTOP_MIN_WIDTH_QUERY = '(min-width: 1200px)';
const TABLET_MIN_WIDTH_QUERY = '(min-width: 768px)';
const HOVER_FINE_QUERY = '(hover: hover) and (pointer: fine)';
const STORAGE_PREFIX = 'apex.pref.sidebar.collapsed';

/**
 * Controla o estado responsivo e persistido da barra lateral (Sidebar),
 * adaptando largura, modo drawer mobile e preferencias por variante/usuario.
 */
@Injectable({ providedIn: 'root' })
export class SidebarStateService {
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router, { optional: true });
  private readonly auth = inject(AuthService, { optional: true });
  private readonly isBrowser = isPlatformBrowser(this.platformId);

  private readonly desktopCollapsedState = signal(false);
  private readonly tabletExpandedState = signal(false);
  private readonly mobileOpenState = signal(false);
  private readonly hoverCapableState = signal(this.readHoverCapability());
  readonly viewportTier = signal<ApexViewportTier>(this.readViewportTier());

  readonly desktopCollapsed = this.desktopCollapsedState.asReadonly();
  readonly tabletExpanded = this.tabletExpandedState.asReadonly();
  readonly mobileOpen = this.mobileOpenState.asReadonly();
  readonly canHoverTooltips = computed(() => this.hoverCapableState() && this.isCollapsed() && !this.isDrawerMode());

  readonly isDrawerMode = computed(() => this.viewportTier() === 'mobile');
  readonly isCollapsed = computed(() => {
    const tier = this.viewportTier();
    if (tier === 'desktop') {
      return this.desktopCollapsedState();
    }
    if (tier === 'tablet') {
      return !this.tabletExpandedState();
    }
    return false;
  });

  readonly effectiveWidth = computed(() => {
    if (this.isDrawerMode()) {
      return '0px';
    }
    return this.isCollapsed() ? 'var(--apex-sidebar-collapsed-width)' : 'var(--apex-sidebar-width)';
  });

  private readonly userScope = computed(() => {
    const userSignal = this.auth && typeof this.auth.user === 'function' ? this.auth.user : null;
    const login = userSignal ? userSignal()?.login?.trim() : null;
    return login ? login.toLowerCase() : 'anon';
  });

  readonly storageKey = computed(() => `${STORAGE_PREFIX}.${APP_VARIANT}.${this.userScope()}`);

  constructor() {
    this.listenViewportChanges();
    this.listenNavigationChanges();

    effect(() => {
      const key = this.storageKey();
      this.desktopCollapsedState.set(this.readCollapsedPreference(key));
    });
  }

  toggle(): void {
    const tier = this.viewportTier();
    if (tier === 'desktop') {
      this.setDesktopCollapsed(!this.desktopCollapsedState());
      return;
    }
    if (tier === 'tablet') {
      this.tabletExpandedState.update((expanded) => !expanded);
      return;
    }
    this.mobileOpenState.update((open) => !open);
  }

  setDesktopCollapsed(collapsed: boolean): void {
    this.desktopCollapsedState.set(collapsed);
    this.writeStorage(this.storageKey(), collapsed ? '1' : '0');
  }

  setTabletExpanded(expanded: boolean): void {
    this.tabletExpandedState.set(expanded);
  }

  setMobileOpen(open: boolean): void {
    this.mobileOpenState.set(open);
  }

  collapseTransientMenus(): void {
    if (this.viewportTier() === 'tablet') {
      this.tabletExpandedState.set(false);
    }
    if (this.viewportTier() === 'mobile') {
      this.mobileOpenState.set(false);
    }
  }

  private listenViewportChanges(): void {
    if (!this.isBrowser || typeof window.matchMedia !== 'function') {
      return;
    }
    const desktopMedia = window.matchMedia(DESKTOP_MIN_WIDTH_QUERY);
    const tabletMedia = window.matchMedia(TABLET_MIN_WIDTH_QUERY);
    const hoverMedia = window.matchMedia(HOVER_FINE_QUERY);

    const syncTier = (): void => {
      const nextTier: ApexViewportTier = desktopMedia.matches
        ? 'desktop'
        : tabletMedia.matches
          ? 'tablet'
          : 'mobile';
      const prevTier = this.viewportTier();
      if (prevTier !== nextTier) {
        this.viewportTier.set(nextTier);
        if (nextTier !== 'mobile') {
          this.mobileOpenState.set(false);
        }
        if (nextTier !== 'tablet') {
          this.tabletExpandedState.set(false);
        }
      }
    };

    const syncHover = (): void => {
      this.hoverCapableState.set(hoverMedia.matches);
    };

    desktopMedia.addEventListener('change', syncTier);
    tabletMedia.addEventListener('change', syncTier);
    hoverMedia.addEventListener('change', syncHover);

    this.destroyRef.onDestroy(() => {
      desktopMedia.removeEventListener('change', syncTier);
      tabletMedia.removeEventListener('change', syncTier);
      hoverMedia.removeEventListener('change', syncHover);
    });
  }

  private listenNavigationChanges(): void {
    if (!this.router?.events) {
      return;
    }
    const sub = this.router.events
      .pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd))
      .subscribe(() => this.collapseTransientMenus());
    this.destroyRef.onDestroy(() => sub.unsubscribe());
  }

  private readViewportTier(): ApexViewportTier {
    if (!this.isBrowser || typeof window.matchMedia !== 'function') {
      return 'desktop';
    }
    if (window.matchMedia(DESKTOP_MIN_WIDTH_QUERY).matches) {
      return 'desktop';
    }
    if (window.matchMedia(TABLET_MIN_WIDTH_QUERY).matches) {
      return 'tablet';
    }
    return 'mobile';
  }

  private readHoverCapability(): boolean {
    if (!this.isBrowser || typeof window.matchMedia !== 'function') {
      return false;
    }
    return window.matchMedia(HOVER_FINE_QUERY).matches;
  }

  private readCollapsedPreference(key: string): boolean {
    const raw = this.readStorage(key);
    return raw === '1' || raw === 'true';
  }

  private readStorage(key: string): string | null {
    if (!this.isBrowser) {
      return null;
    }
    try {
      return globalThis.localStorage?.getItem(key) ?? null;
    } catch {
      return null;
    }
  }

  private writeStorage(key: string, value: string): void {
    if (!this.isBrowser) {
      return;
    }
    try {
      globalThis.localStorage?.setItem(key, value);
    } catch {
      // Storage indisponivel em contexto restrito; mantem preferencia apenas em memoria.
    }
  }
}
