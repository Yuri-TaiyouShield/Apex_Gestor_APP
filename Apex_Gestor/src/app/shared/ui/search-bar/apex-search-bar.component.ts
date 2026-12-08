import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild
} from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

@Component({
  selector: 'apex-search-bar',
  standalone: true,
  imports: [IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="search-shell" [class.is-disabled]="disabled()" [class.is-loading]="loading()">
      <ion-icon name="search-outline" class="leading-icon" aria-hidden="true"></ion-icon>
      <input
        #inputRef
        type="search"
        class="search-input"
        [value]="draft()"
        [placeholder]="placeholder()"
        [disabled]="disabled()"
        [attr.aria-label]="ariaLabel()"
        autocomplete="off"
        (input)="onInput($event)"
        (keydown.enter)="commitImmediate()"
      />
      @if (loading()) {
        <span class="search-spinner" role="status" aria-label="Pesquisando"></span>
      }
      @if (draft().length > 0 && !disabled()) {
        <button
          type="button"
          class="clear-btn"
          aria-label="Limpar pesquisa"
          title="Limpar pesquisa"
          (click)="clear()"
        >
          <ion-icon name="close-outline" aria-hidden="true"></ion-icon>
        </button>
      }
    </div>
  `,
  styles: [`
    :host {
      display: block;
      width: 100%;
    }

    .search-shell {
      align-items: center;
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: flex;
      gap: 8px;
      min-height: var(--apex-control-height);
      padding: 0 10px 0 12px;
      transition: border-color var(--apex-duration-fast) var(--apex-ease), box-shadow var(--apex-duration-fast) var(--apex-ease);
    }

    .search-shell:focus-within {
      border-color: var(--apex-brand-primary);
      box-shadow: 0 0 0 2px color-mix(in srgb, var(--apex-brand-primary) 20%, transparent);
    }

    .search-shell.is-disabled {
      opacity: 0.6;
    }

    .leading-icon {
      color: var(--apex-text-muted);
      flex: 0 0 auto;
      font-size: 1.05rem;
    }

    .search-input {
      background: transparent;
      border: 0;
      color: var(--apex-text-primary);
      flex: 1 1 auto;
      font-family: inherit;
      font-size: var(--apex-font-size-sm);
      min-width: 0;
      outline: none;
      padding: 8px 0;
    }

    .search-input::placeholder {
      color: var(--apex-text-muted);
    }

    .search-input::-webkit-search-cancel-button {
      -webkit-appearance: none;
      appearance: none;
    }

    .search-spinner {
      animation: apex-search-spin 0.8s linear infinite;
      border: 2px solid color-mix(in srgb, var(--apex-brand-primary) 24%, transparent);
      border-top-color: var(--apex-brand-primary);
      border-radius: 50%;
      flex: 0 0 auto;
      height: 14px;
      width: 14px;
    }

    .clear-btn {
      align-items: center;
      background: transparent;
      border: 0;
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-muted);
      cursor: pointer;
      display: inline-flex;
      flex: 0 0 auto;
      height: 28px;
      justify-content: center;
      transition: background-color var(--apex-duration-fast) var(--apex-ease), color var(--apex-duration-fast) var(--apex-ease);
      width: 28px;
    }

    .clear-btn:hover {
      background: var(--apex-primary-faint);
      color: var(--apex-text-primary);
    }

    @keyframes apex-search-spin {
      to { transform: rotate(360deg); }
    }

    @media (prefers-reduced-motion: reduce) {
      .search-shell,
      .clear-btn {
        transition: none;
      }

      .search-spinner {
        animation: none;
      }
    }
  `]
})
export class ApexSearchBarComponent {
  private readonly destroyRef = inject(DestroyRef);
  private readonly inputRef = viewChild<ElementRef<HTMLInputElement>>('inputRef');

  readonly value = input('');
  readonly placeholder = input('Pesquisar...');
  readonly ariaLabel = input('Pesquisar registros');
  readonly debounceMs = input(150);
  readonly loading = input(false);
  readonly disabled = input(false);

  readonly valueChange = output<string>();
  readonly cleared = output<void>();

  readonly draft = signal('');

  private debounceTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    effect(() => {
      this.draft.set(this.value());
    });

    this.destroyRef.onDestroy(() => this.clearPendingTimer());
  }

  onInput(event: Event): void {
    const next = (event.target as HTMLInputElement).value;
    this.draft.set(next);
    this.clearPendingTimer();

    const waitMs = Math.max(0, this.debounceMs());
    if (waitMs === 0) {
      this.valueChange.emit(next);
      return;
    }
    this.debounceTimer = setTimeout(() => {
      this.debounceTimer = null;
      this.valueChange.emit(this.draft());
    }, waitMs);
  }

  commitImmediate(): void {
    this.clearPendingTimer();
    this.valueChange.emit(this.draft());
  }

  clear(): void {
    this.clearPendingTimer();
    this.draft.set('');
    this.valueChange.emit('');
    this.cleared.emit();
    this.inputRef()?.nativeElement.focus();
  }

  private clearPendingTimer(): void {
    if (this.debounceTimer !== null) {
      clearTimeout(this.debounceTimer);
      this.debounceTimer = null;
    }
  }
}
