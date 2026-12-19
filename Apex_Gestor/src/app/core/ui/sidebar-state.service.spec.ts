import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { NavigationEnd, Router } from '@angular/router';
import { Subject } from 'rxjs';

import { AuthService } from '../auth.service';
import { AuthResponse } from '../models';
import { SidebarStateService } from './sidebar-state.service';

interface FakeMediaQuery {
  matches: boolean;
  media: string;
  listeners: Set<(event: MediaQueryListEvent) => void>;
  addEventListener: (_type: string, listener: (event: MediaQueryListEvent) => void) => void;
  removeEventListener: (_type: string, listener: (event: MediaQueryListEvent) => void) => void;
  trigger: (matches: boolean) => void;
}

describe('SidebarStateService', () => {
  let mediaQueries: Map<string, FakeMediaQuery>;
  let routerEvents: Subject<NavigationEnd>;
  let authUser: ReturnType<typeof signal<AuthResponse | null>>;

  function installMatchMedia(initial: Record<string, boolean>): void {
    mediaQueries = new Map<string, FakeMediaQuery>();
    spyOn(window, 'matchMedia').and.callFake((query: string) => {
      let existing = mediaQueries.get(query);
      if (!existing) {
        const listeners = new Set<(event: MediaQueryListEvent) => void>();
        existing = {
          matches: initial[query] ?? false,
          media: query,
          listeners,
          addEventListener: (_type, listener) => listeners.add(listener),
          removeEventListener: (_type, listener) => listeners.delete(listener),
          trigger(nextMatches: boolean) {
            this.matches = nextMatches;
            const event = { matches: nextMatches, media: query } as MediaQueryListEvent;
            listeners.forEach((cb) => cb(event));
          }
        };
        mediaQueries.set(query, existing);
      }
      return existing as unknown as MediaQueryList;
    });
  }

  function createService(initialUser: AuthResponse | null = null): SidebarStateService {
    routerEvents = new Subject<NavigationEnd>();
    authUser = signal<AuthResponse | null>(initialUser);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        SidebarStateService,
        { provide: Router, useValue: { events: routerEvents.asObservable() } },
        { provide: AuthService, useValue: { user: authUser.asReadonly() } }
      ]
    });
    const service = TestBed.inject(SidebarStateService);
    TestBed.flushEffects();
    return service;
  }

  afterEach(() => {
    localStorage.clear();
  });

  it('inicia expandida no desktop, alterna para recolhida e persiste por usuario', () => {
    installMatchMedia({
      '(min-width: 1200px)': true,
      '(min-width: 768px)': true,
      '(hover: hover) and (pointer: fine)': true
    });

    const userA = { login: 'OperadorA' } as AuthResponse;
    const service = createService(userA);

    expect(service.viewportTier()).toBe('desktop');
    expect(service.isCollapsed()).toBeFalse();
    expect(service.effectiveWidth()).toBe('var(--apex-sidebar-width)');
    expect(service.canHoverTooltips()).toBeFalse();

    service.toggle();
    TestBed.flushEffects();

    expect(service.isCollapsed()).toBeTrue();
    expect(service.effectiveWidth()).toBe('var(--apex-sidebar-collapsed-width)');
    expect(service.canHoverTooltips()).toBeTrue();
    expect(localStorage.getItem(service.storageKey())).toBe('1');

    // Trocar usuario deve ler preferencia propria isolada sem vazar o estado do usuario anterior
    authUser.set({ login: 'OperadorB' } as AuthResponse);
    TestBed.flushEffects();
    expect(service.isCollapsed()).toBeFalse();

    // Retornar ao usuario A restaura preferencia persistida
    authUser.set(userA);
    TestBed.flushEffects();
    expect(service.isCollapsed()).toBeTrue();
  });

  it('inicia recolhida no tablet para liberar largura e recolhe automaticamente ao navegar', () => {
    installMatchMedia({
      '(min-width: 1200px)': false,
      '(min-width: 768px)': true,
      '(hover: hover) and (pointer: fine)': false
    });

    const service = createService();

    expect(service.viewportTier()).toBe('tablet');
    expect(service.isDrawerMode()).toBeFalse();
    expect(service.isCollapsed()).toBeTrue();
    expect(service.canHoverTooltips()).toBeFalse();

    service.toggle();
    expect(service.isCollapsed()).toBeFalse();
    expect(service.effectiveWidth()).toBe('var(--apex-sidebar-width)');

    routerEvents.next(new NavigationEnd(1, '/clients', '/clients'));
    expect(service.isCollapsed()).toBeTrue();
  });

  it('entra em modo drawer no mobile e limpa estado ao transicionar de viewport', () => {
    installMatchMedia({
      '(min-width: 1200px)': false,
      '(min-width: 768px)': false,
      '(hover: hover) and (pointer: fine)': false
    });

    const service = createService();

    expect(service.viewportTier()).toBe('mobile');
    expect(service.isDrawerMode()).toBeTrue();
    expect(service.isCollapsed()).toBeFalse();
    expect(service.effectiveWidth()).toBe('0px');

    service.toggle();
    expect(service.mobileOpen()).toBeTrue();

    routerEvents.next(new NavigationEnd(2, '/products', '/products'));
    expect(service.mobileOpen()).toBeFalse();

    service.setMobileOpen(true);
    mediaQueries.get('(min-width: 768px)')?.trigger(true);
    mediaQueries.get('(min-width: 1200px)')?.trigger(true);
    expect(service.viewportTier()).toBe('desktop');
    expect(service.mobileOpen()).toBeFalse();
  });
});
