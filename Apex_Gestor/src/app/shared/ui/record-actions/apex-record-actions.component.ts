import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  HostListener,
  computed,
  inject,
  input,
  output,
  signal,
  viewChild
} from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

export interface ApexExtraAction {
  id: string;
  label: string;
  icon?: string;
  tone?: 'default' | 'warning' | 'danger' | 'success';
  disabled?: boolean;
}

@Component({
  selector: 'apex-record-actions',
  standalone: true,
  imports: [IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="record-actions">
      @if (canView()) {
        <ion-button
          size="small"
          fill="clear"
          type="button"
          [attr.aria-label]="'Visualizar ' + recordLabel()"
          title="Visualizar"
          (click)="viewed.emit()"
        >
          <ion-icon slot="icon-only" name="eye-outline" aria-hidden="true"></ion-icon>
        </ion-button>
      }

      @if (canEdit() && !isLocked()) {
        <ion-button
          size="small"
          fill="clear"
          type="button"
          [attr.aria-label]="'Editar ' + recordLabel()"
          title="Editar"
          (click)="edited.emit()"
        >
          <ion-icon slot="icon-only" name="create-outline" aria-hidden="true"></ion-icon>
        </ion-button>
      }

      @if (!compactMenu() && showToggleAction() && !isLocked()) {
        <ion-button
          size="small"
          fill="clear"
          type="button"
          [color]="isActive() ? 'danger' : 'success'"
          [attr.aria-label]="toggleActionLabel() + ' ' + recordLabel()"
          [title]="toggleActionLabel()"
          (click)="toggledStatus.emit()"
        >
          <ion-icon
            slot="icon-only"
            [name]="isActive() ? 'ban-outline' : 'checkmark-circle-outline'"
            aria-hidden="true"
          ></ion-icon>
        </ion-button>
      }

      @if (!compactMenu() && canDelete() && !isLocked()) {
        <ion-button
          size="small"
          fill="clear"
          type="button"
          color="danger"
          [attr.aria-label]="'Excluir ' + recordLabel()"
          title="Excluir"
          (click)="deleted.emit()"
        >
          <ion-icon slot="icon-only" name="trash-outline" aria-hidden="true"></ion-icon>
        </ion-button>
      }

      @if (hasOverflowItems()) {
        <div class="menu-anchor">
          <ion-button
            #menuTrigger
            size="small"
            fill="clear"
            type="button"
            aria-haspopup="menu"
            [attr.aria-expanded]="menuOpen()"
            [attr.aria-label]="'Mais ações para ' + recordLabel()"
            title="Mais ações"
            (click)="toggleMenu()"
          >
            <ion-icon slot="icon-only" name="ellipsis-vertical-outline" aria-hidden="true"></ion-icon>
          </ion-button>

          @if (menuOpen()) {
            <div
              #menuEl
              class="actions-menu"
              role="menu"
              tabindex="-1"
              [attr.aria-label]="'Ações de ' + recordLabel()"
              [style.top.px]="menuPosition()?.top ?? null"
              [style.left.px]="menuPosition()?.left ?? null"
              [class.is-fixed]="menuPosition() !== null"
              (keydown)="onMenuKeydown($event)"
            >
              @if (compactMenu() && showToggleAction() && !isLocked()) {
                <button
                  type="button"
                  role="menuitem"
                  class="menu-item"
                  [class.is-danger]="isActive()"
                  [class.is-success]="!isActive()"
                  (click)="triggerToggleFromMenu()"
                >
                  <ion-icon
                    [name]="isActive() ? 'ban-outline' : 'checkmark-circle-outline'"
                    aria-hidden="true"
                  ></ion-icon>
                  <span>{{ toggleActionLabel() }}</span>
                </button>
              }

              @if (compactMenu() && canDelete() && !isLocked()) {
                <button
                  type="button"
                  role="menuitem"
                  class="menu-item is-danger"
                  (click)="triggerDeleteFromMenu()"
                >
                  <ion-icon name="trash-outline" aria-hidden="true"></ion-icon>
                  <span>Excluir</span>
                </button>
              }

              @for (action of extraActions(); track action.id) {
                <button
                  type="button"
                  role="menuitem"
                  class="menu-item"
                  [class.is-danger]="action.tone === 'danger'"
                  [class.is-warning]="action.tone === 'warning'"
                  [class.is-success]="action.tone === 'success'"
                  [disabled]="action.disabled"
                  (click)="triggerExtraAction(action.id)"
                >
                  @if (action.icon) {
                    <ion-icon [name]="action.icon" aria-hidden="true"></ion-icon>
                  }
                  <span>{{ action.label }}</span>
                </button>
              }
            </div>
          }
        </div>
      }
    </div>
  `,
  styles: [`
    :host {
      display: inline-block;
    }

    .record-actions {
      align-items: center;
      display: inline-flex;
      gap: 2px;
      justify-content: flex-end;
    }

    .menu-anchor {
      position: relative;
    }

    .actions-menu {
      background: var(--apex-bg-surface-elevated);
      border: 1px solid var(--apex-border-strong);
      border-radius: var(--apex-radius-md);
      box-shadow: var(--apex-shadow-lg);
      display: grid;
      gap: 2px;
      min-width: 176px;
      padding: 6px;
      position: absolute;
      right: 0;
      top: calc(100% + 4px);
      z-index: var(--apex-z-dropdown);
    }

    .actions-menu.is-fixed {
      position: fixed;
      right: auto;
      z-index: var(--apex-z-modal);
    }

    .menu-item {
      align-items: center;
      background: transparent;
      border: 0;
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-primary);
      cursor: pointer;
      display: flex;
      font-family: inherit;
      font-size: var(--apex-font-size-xs);
      font-weight: 600;
      gap: 8px;
      padding: 8px 10px;
      text-align: left;
      width: 100%;
    }

    .menu-item:hover:not(:disabled),
    .menu-item:focus-visible:not(:disabled) {
      background: var(--apex-primary-faint);
      outline: 2px solid var(--apex-focus-ring);
      outline-offset: -2px;
    }

    .menu-item.is-danger {
      color: var(--apex-status-danger);
    }

    .menu-item.is-warning {
      color: var(--apex-status-warning);
    }

    .menu-item.is-success {
      color: var(--apex-status-success);
    }

    .menu-item:disabled {
      cursor: not-allowed;
      opacity: 0.45;
    }
  `]
})
export class ApexRecordActionsComponent {
  private readonly hostRef = inject(ElementRef);
  private readonly menuTriggerRef = viewChild<ElementRef<HTMLElement>>('menuTrigger');
  private readonly menuElRef = viewChild<ElementRef<HTMLElement>>('menuEl');

  readonly canView = input(true);
  readonly canEdit = input(true);
  readonly canToggleStatus = input(true);
  readonly canDeactivate = input<boolean | null>(null);
  readonly canReactivate = input<boolean | null>(null);
  readonly canDelete = input(false);
  readonly isActive = input(true);
  readonly isLocked = input(false);
  readonly recordLabel = input('registro');
  readonly compactMenu = input(false);
  readonly extraActions = input<ApexExtraAction[]>([]);

  readonly viewed = output<void>();
  readonly edited = output<void>();
  readonly toggledStatus = output<void>();
  readonly deleted = output<void>();
  readonly extraAction = output<string>();

  readonly menuOpen = signal(false);
  readonly menuPosition = signal<{ top: number; left: number } | null>(null);

  readonly showToggleAction = computed(() =>
    this.isActive()
      ? (this.canDeactivate() ?? this.canToggleStatus())
      : (this.canReactivate() ?? this.canToggleStatus())
  );

  readonly toggleActionLabel = computed(() => (this.isActive() ? 'Desativar' : 'Reativar'));

  readonly hasOverflowItems = computed(() => {
    if (this.extraActions().length > 0) {
      return true;
    }
    return this.compactMenu()
      && !this.isLocked()
      && (this.showToggleAction() || this.canDelete());
  });

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (!this.menuOpen()) {
      return;
    }
    const target = event.target as Node | null;
    if (target && !(this.hostRef.nativeElement as HTMLElement).contains(target)) {
      this.closeMenu();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (!this.menuOpen()) {
      return;
    }
    const focusInsideMenu = Boolean(
      this.menuElRef()?.nativeElement.contains(document.activeElement)
    );
    this.closeMenu(focusInsideMenu);
  }

  @HostListener('window:scroll')
  @HostListener('window:resize')
  onViewportMove(): void {
    if (this.menuOpen()) {
      this.closeMenu();
    }
  }

  toggleMenu(): void {
    if (this.menuOpen()) {
      this.closeMenu();
      return;
    }

    this.menuPosition.set(this.computeFixedPosition());
    this.menuOpen.set(true);
    queueMicrotask(() => {
      const firstItem = this.menuElRef()?.nativeElement.querySelector(
        '[role="menuitem"]:not(:disabled)'
      ) as HTMLElement | null;
      firstItem?.focus();
    });
  }

  onMenuKeydown(event: KeyboardEvent): void {
    const menuEl = this.menuElRef()?.nativeElement;
    if (!menuEl) {
      return;
    }
    const items = Array.from(
      menuEl.querySelectorAll('[role="menuitem"]:not(:disabled)')
    ) as HTMLElement[];
    if (items.length === 0) {
      return;
    }
    const currentIndex = items.indexOf(document.activeElement as HTMLElement);
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      items[(currentIndex + 1) % items.length].focus();
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      items[(currentIndex - 1 + items.length) % items.length].focus();
    } else if (event.key === 'Home') {
      event.preventDefault();
      items[0].focus();
    } else if (event.key === 'End') {
      event.preventDefault();
      items[items.length - 1].focus();
    }
  }

  triggerToggleFromMenu(): void {
    this.closeMenu();
    this.toggledStatus.emit();
  }

  triggerDeleteFromMenu(): void {
    this.closeMenu();
    this.deleted.emit();
  }

  triggerExtraAction(id: string): void {
    this.closeMenu();
    this.extraAction.emit(id);
  }

  private closeMenu(restoreTriggerFocus = false): void {
    this.menuOpen.set(false);
    this.menuPosition.set(null);
    if (restoreTriggerFocus) {
      const triggerEl = this.menuTriggerRef()?.nativeElement as (HTMLElement & { setFocus?: () => Promise<void> }) | undefined;
      if (triggerEl && typeof triggerEl.setFocus === 'function') {
        void triggerEl.setFocus();
      } else {
        triggerEl?.focus();
      }
    }
  }

  private computeFixedPosition(): { top: number; left: number } | null {
    const triggerEl = this.menuTriggerRef()?.nativeElement;
    if (!triggerEl || typeof triggerEl.getBoundingClientRect !== 'function') {
      return null;
    }
    const rect = triggerEl.getBoundingClientRect();
    if (rect.width === 0 && rect.height === 0) {
      return null;
    }
    const menuWidth = 184;
    const approxMenuHeight = 112;
    const viewportWidth = typeof window !== 'undefined' ? window.innerWidth : 1280;
    const viewportHeight = typeof window !== 'undefined' ? window.innerHeight : 800;

    const left = Math.max(8, Math.min(rect.right - menuWidth, viewportWidth - menuWidth - 8));
    const openUpward = rect.bottom + approxMenuHeight > viewportHeight - 12 && rect.top > approxMenuHeight;
    const top = openUpward
      ? Math.max(8, rect.top - approxMenuHeight - 4)
      : Math.min(viewportHeight - 48, rect.bottom + 4);

    return { top, left };
  }
}
