import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

import { APEX_NAV_ITEMS } from '../../../core/feature-menu.config';
import { SessionService } from '../../../core/session.service';
import { WorkspaceTab, WorkspaceTabsService } from '../../../core/workspace-tabs.service';

@Component({
  selector: 'app-workspace-tab-bar',
  standalone: true,
  imports: [CommonModule, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (tabsService.tabs().length > 0) {
      <div class="workspace-tab-bar" role="tablist" aria-label="Abas abertas no workspace">
        <div class="workspace-tab-scroll">
          @for (tab of tabsService.tabs(); track tab.id) {
            <div
              class="workspace-tab"
              [class.is-active]="tabsService.activeTabId() === tab.id"
              [class.is-dirty]="tab.dirty"
            >
              <button
                type="button"
                class="workspace-tab__trigger"
                role="tab"
                [attr.aria-selected]="tabsService.activeTabId() === tab.id"
                [attr.title]="tab.title + (tab.dirty ? ' (alterações não salvas)' : '')"
                (click)="activate(tab)"
              >
                <ion-icon [name]="tab.icon" aria-hidden="true"></ion-icon>
                <span class="workspace-tab__title">{{ tab.title }}</span>
                @if (tab.dirty) {
                  <span class="workspace-tab__dirty-dot" title="Alterações não salvas" aria-label="Alterações não salvas"></span>
                }
              </button>
              @if (tab.closable) {
                <button
                  type="button"
                  class="workspace-tab__close"
                  [attr.aria-label]="'Fechar aba ' + tab.title"
                  title="Fechar aba"
                  (click)="close($event, tab)"
                >
                  <ion-icon name="close-outline" aria-hidden="true"></ion-icon>
                </button>
              }
            </div>
          }
        </div>
        <div class="workspace-tab-actions">
          @if (canOpenPdv()) {
            <button
              type="button"
              class="workspace-tab-quick"
              title="Abrir PDV em nova aba"
              (click)="openQuick('/pos')"
            >
              <ion-icon name="cart-outline" aria-hidden="true"></ion-icon>
              <span>+ PDV</span>
            </button>
          }
          @if (canOpenClients()) {
            <button
              type="button"
              class="workspace-tab-quick"
              title="Abrir Clientes em nova aba"
              (click)="openQuick('/clients')"
            >
              <ion-icon name="people-outline" aria-hidden="true"></ion-icon>
              <span>+ Clientes</span>
            </button>
          }
        </div>
      </div>
    }
  `,
  styles: [`
    .workspace-tab-bar {
      align-items: center;
      background: var(--apex-surface-subtle, var(--apex-bg-card));
      border-bottom: 1px solid var(--apex-border);
      display: flex;
      gap: 8px;
      justify-content: space-between;
      min-height: 40px;
      padding: 4px 12px;
      width: 100%;
      z-index: 5;
    }

    .workspace-tab-scroll {
      align-items: center;
      display: flex;
      flex: 1 1 auto;
      gap: 6px;
      min-width: 0;
      overflow-x: auto;
      scrollbar-width: thin;
    }

    .workspace-tab {
      align-items: center;
      background: var(--apex-bg-page, transparent);
      border: 1px solid var(--apex-border);
      border-radius: 8px;
      display: inline-flex;
      flex: 0 0 auto;
      max-width: 220px;
      transition: background-color 140ms ease, border-color 140ms ease;
    }

    .workspace-tab.is-active {
      background: var(--apex-bg-card);
      border-color: var(--apex-primary);
      box-shadow: 0 1px 4px rgba(15, 23, 42, 0.08);
    }

    .workspace-tab__trigger {
      align-items: center;
      background: transparent;
      border: 0;
      color: var(--apex-text-primary);
      cursor: pointer;
      display: inline-flex;
      font-size: 0.82rem;
      font-weight: 600;
      gap: 6px;
      min-width: 0;
      padding: 6px 8px;
    }

    .workspace-tab.is-active .workspace-tab__trigger {
      color: var(--apex-primary);
    }

    .workspace-tab__title {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    .workspace-tab__dirty-dot {
      background: var(--apex-status-warning, #d97706);
      border-radius: 999px;
      flex: 0 0 auto;
      height: 7px;
      width: 7px;
    }

    .workspace-tab__close {
      align-items: center;
      background: transparent;
      border: 0;
      border-radius: 6px;
      color: var(--apex-text-muted);
      cursor: pointer;
      display: inline-flex;
      height: 24px;
      justify-content: center;
      margin-right: 4px;
      width: 24px;
    }

    .workspace-tab__close:hover {
      background: rgba(239, 68, 68, 0.12);
      color: var(--apex-status-danger, #dc2626);
    }

    .workspace-tab-actions {
      align-items: center;
      display: flex;
      flex: 0 0 auto;
      gap: 6px;
    }

    .workspace-tab-quick {
      align-items: center;
      background: transparent;
      border: 1px dashed var(--apex-border);
      border-radius: 8px;
      color: var(--apex-text-muted);
      cursor: pointer;
      display: inline-flex;
      font-size: 0.76rem;
      font-weight: 600;
      gap: 4px;
      padding: 5px 8px;
      white-space: nowrap;
    }

    .workspace-tab-quick:hover {
      border-color: var(--apex-primary);
      color: var(--apex-primary);
    }

    @media (max-width: 680px) {
      .workspace-tab-actions {
        display: none;
      }
    }
  `]
})
export class WorkspaceTabBarComponent {
  readonly tabsService = inject(WorkspaceTabsService);
  private readonly session = inject(SessionService, { optional: true });

  readonly canOpenPdv = computed(() => this.canOpenPath('/pos'));
  readonly canOpenClients = computed(() => this.canOpenPath('/clients'));

  private canOpenPath(path: string): boolean {
    if (!this.session || typeof this.session.hasAnyRole !== 'function') {
      return false;
    }
    const nav = APEX_NAV_ITEMS.find((item) => item.path === path);
    if (!nav) {
      return false;
    }
    return this.session.hasAnyRole(nav.allowedRoles);
  }

  activate(tab: WorkspaceTab): void {
    this.tabsService.activateTab(tab.id);
  }

  close(event: Event, tab: WorkspaceTab): void {
    event.stopPropagation();
    void this.tabsService.closeTab(tab.id);
  }

  openQuick(url: string): void {
    this.tabsService.openTab(url);
  }
}
