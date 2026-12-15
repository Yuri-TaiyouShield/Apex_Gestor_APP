import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

@Component({
  selector: 'apex-pagination',
  standalone: true,
  imports: [IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="pagination-bar" aria-label="Paginação da listagem">
      <div class="pagination-summary">
        @if (totalItems() === 0) {
          <span>Mostrando 0 de 0 {{ itemLabel() }}</span>
        } @else {
          <span>
            Mostrando <strong>{{ rangeStart() }}–{{ rangeEnd() }}</strong> de
            <strong>{{ totalItems() }}</strong> {{ itemLabel() }}
          </span>
        }
      </div>

      <div class="pagination-controls">
        @if (pageSizeOptions().length > 1) {
          <label class="size-selector">
            <span>Por página</span>
            <select
              [value]="pageSize()"
              aria-label="Itens por página"
              (change)="onSizeChange($event)"
            >
              @for (size of pageSizeOptions(); track size) {
                <option [value]="size" [selected]="size === pageSize()">{{ size }}</option>
              }
            </select>
          </label>
        }

        <div class="page-buttons">
          <ion-button
            fill="outline"
            size="small"
            type="button"
            aria-label="Página anterior"
            [disabled]="safePage() <= 1"
            (click)="goTo(safePage() - 1)"
          >
            <ion-icon slot="start" name="chevron-back-outline" aria-hidden="true"></ion-icon>
            Anterior
          </ion-button>

          <span class="page-indicator" aria-current="page">
            Página {{ safePage() }} de {{ totalPages() }}
          </span>

          <ion-button
            fill="outline"
            size="small"
            type="button"
            aria-label="Próxima página"
            [disabled]="safePage() >= totalPages()"
            (click)="goTo(safePage() + 1)"
          >
            Próxima
            <ion-icon slot="end" name="chevron-forward-outline" aria-hidden="true"></ion-icon>
          </ion-button>
        </div>
      </div>
    </nav>
  `,
  styles: [`
    :host {
      display: block;
    }

    .pagination-bar {
      align-items: center;
      border-top: 1px solid var(--apex-border-subtle);
      display: flex;
      flex-wrap: wrap;
      gap: 12px 16px;
      justify-content: space-between;
      padding-top: 14px;
    }

    .pagination-summary {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      font-variant-numeric: tabular-nums;
    }

    .pagination-summary strong {
      color: var(--apex-text-primary);
    }

    .pagination-controls {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      margin-left: auto;
    }

    .size-selector {
      align-items: center;
      color: var(--apex-text-muted);
      display: inline-flex;
      font-size: var(--apex-font-size-xs);
      gap: 6px;
    }

    .size-selector select {
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-primary);
      font-family: inherit;
      font-size: var(--apex-font-size-xs);
      min-height: 30px;
      padding: 2px 8px;
    }

    .page-buttons {
      align-items: center;
      display: inline-flex;
      gap: 8px;
    }

    .page-indicator {
      color: var(--apex-text-secondary);
      font-size: var(--apex-font-size-xs);
      font-variant-numeric: tabular-nums;
      font-weight: 600;
      padding: 0 4px;
    }
  `]
})
export class ApexPaginationComponent {
  readonly page = input(1);
  readonly pageSize = input(20);
  readonly totalItems = input(0);
  readonly pageSizeOptions = input<number[]>([8, 20, 50]);
  readonly itemLabel = input('registros');

  readonly pageChange = output<number>();
  readonly pageSizeChange = output<number>();

  readonly totalPages = computed(() =>
    Math.max(1, Math.ceil(Math.max(0, this.totalItems()) / Math.max(1, this.pageSize())))
  );

  readonly safePage = computed(() =>
    Math.min(Math.max(1, this.page()), this.totalPages())
  );

  readonly rangeStart = computed(() => {
    if (this.totalItems() <= 0) {
      return 0;
    }
    return (this.safePage() - 1) * Math.max(1, this.pageSize()) + 1;
  });

  readonly rangeEnd = computed(() =>
    Math.min(this.totalItems(), this.safePage() * Math.max(1, this.pageSize()))
  );

  goTo(target: number): void {
    const clamped = Math.min(Math.max(1, target), this.totalPages());
    if (clamped !== this.safePage()) {
      this.pageChange.emit(clamped);
    }
  }

  onSizeChange(event: Event): void {
    const raw = Number((event.target as HTMLSelectElement).value);
    if (Number.isFinite(raw) && raw > 0) {
      this.pageSizeChange.emit(raw);
    }
  }
}
