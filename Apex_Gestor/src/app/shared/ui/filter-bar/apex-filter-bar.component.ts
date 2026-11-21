import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

export interface ApexFilterOption {
  value: string;
  label: string;
  count?: number | null;
}

const DEFAULT_STATUS_OPTIONS: ApexFilterOption[] = [
  { value: 'all', label: 'Todos' },
  { value: 'active', label: 'Ativos' },
  { value: 'inactive', label: 'Inativos' }
];

@Component({
  selector: 'apex-filter-bar',
  standalone: true,
  imports: [IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="filter-bar">
      @if (options().length > 0) {
        <div class="status-pills" role="group" [attr.aria-label]="ariaLabel()">
          @for (opt of options(); track opt.value) {
            <button
              type="button"
              class="filter-pill"
              [class.is-active]="status() === opt.value"
              [attr.aria-pressed]="status() === opt.value"
              (click)="statusChange.emit(opt.value)"
            >
              <span>{{ opt.label }}</span>
              @if (opt.count !== undefined && opt.count !== null) {
                <span class="pill-count">{{ opt.count }}</span>
              }
            </button>
          }
        </div>
      }

      <div class="extra-filters">
        <ng-content select="[filter-controls]"></ng-content>
      </div>

      <div class="filter-meta">
        @if (showCounts() && totalCount() !== null && filteredCount() !== null) {
          <span class="result-counter" aria-live="polite">
            <strong>{{ filteredCount() }}</strong> de {{ totalCount() }}
          </span>
        }
        @if (hasActiveFilters()) {
          <button
            type="button"
            class="reset-btn"
            (click)="resetFilters.emit()"
          >
            <ion-icon name="close-outline" aria-hidden="true"></ion-icon>
            Limpar filtros
          </button>
        }
        <ng-content select="[filter-actions]"></ng-content>
      </div>
    </div>
  `,
  styles: [`
    :host {
      display: block;
    }

    .filter-bar {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 10px 14px;
      justify-content: space-between;
    }

    .status-pills {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: inline-flex;
      flex-wrap: wrap;
      gap: 4px;
      padding: 3px;
    }

    .filter-pill {
      align-items: center;
      background: transparent;
      border: 0;
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-muted);
      cursor: pointer;
      display: inline-flex;
      font-family: inherit;
      font-size: var(--apex-font-size-xs);
      font-weight: 650;
      gap: 6px;
      min-height: calc(var(--apex-control-height) - 8px);
      padding: 4px 10px;
      transition: background-color var(--apex-duration-fast) var(--apex-ease), color var(--apex-duration-fast) var(--apex-ease);
    }

    .filter-pill:hover {
      color: var(--apex-text-primary);
    }

    .filter-pill.is-active {
      background: var(--apex-bg-surface);
      box-shadow: var(--apex-shadow-sm);
      color: var(--apex-text-primary);
    }

    .pill-count {
      background: var(--apex-primary-faint);
      border-radius: var(--apex-radius-pill);
      color: var(--apex-text-brand);
      font-size: var(--apex-font-size-2xs);
      font-variant-numeric: tabular-nums;
      padding: 1px 6px;
    }

    .extra-filters {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }

    .extra-filters:empty {
      display: none;
    }

    .filter-meta {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
      margin-left: auto;
    }

    .result-counter {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      font-variant-numeric: tabular-nums;
    }

    .result-counter strong {
      color: var(--apex-text-primary);
      font-weight: 750;
    }

    .reset-btn {
      align-items: center;
      background: transparent;
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-secondary);
      cursor: pointer;
      display: inline-flex;
      font-family: inherit;
      font-size: var(--apex-font-size-xs);
      font-weight: 600;
      gap: 4px;
      padding: 5px 9px;
      transition: border-color var(--apex-duration-fast) var(--apex-ease), color var(--apex-duration-fast) var(--apex-ease);
    }

    .reset-btn:hover {
      border-color: var(--apex-border-strong);
      color: var(--apex-text-primary);
    }

    @media (prefers-reduced-motion: reduce) {
      .filter-pill,
      .reset-btn {
        transition: none;
      }
    }
  `]
})
export class ApexFilterBarComponent {
  readonly status = input<string>('all');
  readonly options = input<ApexFilterOption[]>(DEFAULT_STATUS_OPTIONS);
  readonly totalCount = input<number | null>(null);
  readonly filteredCount = input<number | null>(null);
  readonly ariaLabel = input('Filtrar por status');
  readonly showCounts = input(true);
  readonly hasActiveFilters = input(false);

  readonly statusChange = output<string>();
  readonly resetFilters = output<void>();
}
