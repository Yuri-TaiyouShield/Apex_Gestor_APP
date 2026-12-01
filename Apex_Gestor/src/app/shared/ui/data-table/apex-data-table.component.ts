import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, TemplateRef, contentChild, input, output } from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

import { currency, date, getNestedValue } from '../../../core/view-utils';
import { ApexEmptyStateComponent } from '../empty-state/apex-empty-state.component';
import { ApexSkeletonComponent } from '../skeleton/apex-skeleton.component';

export interface ApexTableColumn {
  key: string;
  label: string;
  sortable?: boolean;
  align?: 'left' | 'center' | 'right';
  width?: string;
  format?: 'text' | 'currency' | 'date';
  cellClass?: string;
}

export interface ApexTableSortChange {
  key: string;
  direction: 'asc' | 'desc';
}

export interface ApexTableCellContext<T extends object = Record<string, unknown>> {
  $implicit: T;
  column: ApexTableColumn;
  index: number;
}

export interface ApexTableActionContext<T extends object = Record<string, unknown>> {
  $implicit: T;
  index: number;
}

@Component({
  selector: 'apex-data-table',
  standalone: true,
  imports: [NgTemplateOutlet, IonIcon, ApexEmptyStateComponent, ApexSkeletonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loading()) {
      <div class="table-wrap" aria-busy="true">
        <table>
          <caption class="apex-sr-only">{{ caption() }}</caption>
          <thead>
            <tr>
              @for (col of columns(); track col.key) {
                <th [style.width]="col.width ?? null" [attr.data-align]="col.align ?? 'left'">
                  {{ col.label }}
                </th>
              }
              @if (actionsTemplate()) {
                <th data-align="right">{{ actionsLabel() }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (idx of skeletonIndexes(); track idx) {
              <tr>
                @for (col of columns(); track col.key) {
                  <td><apex-skeleton height="15px" width="82%" /></td>
                }
                @if (actionsTemplate()) {
                  <td><apex-skeleton height="24px" width="96px" /></td>
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
    } @else if (rows().length === 0) {
      <apex-empty-state [icon]="emptyIcon()" [title]="emptyTitle()" [description]="emptyDescription()">
        <ng-content select="[empty-actions]"></ng-content>
      </apex-empty-state>
    } @else {
      <div class="table-wrap">
        <table>
          <caption class="apex-sr-only">{{ caption() }}</caption>
          <thead>
            <tr>
              @for (col of columns(); track col.key) {
                <th
                  [style.width]="col.width ?? null"
                  [attr.data-align]="col.align ?? 'left'"
                  [attr.aria-sort]="col.sortable ? ariaSortFor(col.key) : null"
                >
                  @if (col.sortable) {
                    <button type="button" class="sort-btn" (click)="toggleSort(col.key)">
                      <span>{{ col.label }}</span>
                      <ion-icon [name]="sortIconFor(col.key)" aria-hidden="true"></ion-icon>
                    </button>
                  } @else {
                    <span>{{ col.label }}</span>
                  }
                </th>
              }
              @if (actionsTemplate()) {
                <th data-align="right">{{ actionsLabel() }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (row of rows(); track resolveTrackKey(row, $index)) {
              <tr [class.is-clickable]="clickableRows()" (click)="onRowClick(row)">
                @for (col of columns(); track col.key) {
                  <td [attr.data-align]="col.align ?? 'left'" [class]="col.cellClass ?? ''">
                    @if (cellTemplate(); as customCell) {
                      <ng-container
                        *ngTemplateOutlet="customCell; context: { $implicit: row, column: col, index: $index }"
                      ></ng-container>
                    } @else {
                      {{ formatValue(row, col) }}
                    }
                  </td>
                }
                @if (actionsTemplate(); as customActions) {
                  <td data-align="right" class="actions-cell" (click)="$event.stopPropagation()">
                    <ng-container
                      *ngTemplateOutlet="customActions; context: { $implicit: row, index: $index }"
                    ></ng-container>
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
  styles: [`
    :host {
      display: block;
    }

    .table-wrap {
      overflow-x: auto;
      width: 100%;
    }

    table {
      border-collapse: collapse;
      width: 100%;
    }

    th,
    td {
      border-bottom: 1px solid var(--apex-border-subtle);
      padding: 11px 12px;
      text-align: left;
      vertical-align: middle;
    }

    th[data-align="right"],
    td[data-align="right"] {
      text-align: right;
    }

    th[data-align="center"],
    td[data-align="center"] {
      text-align: center;
    }

    th {
      background: var(--apex-bg-surface-muted);
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      font-weight: 700;
      letter-spacing: 0.02em;
      text-transform: uppercase;
      white-space: nowrap;
    }

    tbody tr {
      transition: background-color var(--apex-duration-fast) var(--apex-ease);
    }

    tbody tr:hover {
      background: var(--apex-primary-faint);
    }

    tbody tr.is-clickable {
      cursor: pointer;
    }

    tbody tr:last-child td {
      border-bottom: 0;
    }

    .sort-btn {
      align-items: center;
      background: transparent;
      border: 0;
      color: inherit;
      cursor: pointer;
      display: inline-flex;
      font: inherit;
      gap: 6px;
      letter-spacing: inherit;
      padding: 0;
      text-transform: inherit;
    }

    .sort-btn:hover {
      color: var(--apex-text-primary);
    }

    .actions-cell {
      white-space: nowrap;
    }

    @media (prefers-reduced-motion: reduce) {
      tbody tr {
        transition: none;
      }
    }
  `]
})
export class ApexDataTableComponent<T extends object = Record<string, unknown>> {
  readonly columns = input.required<ApexTableColumn[]>();
  readonly rows = input<readonly T[]>([]);
  readonly rowKey = input<string | ((row: T, index: number) => string | number)>('id');
  readonly sortKey = input<string | null>(null);
  readonly sortDirection = input<'asc' | 'desc'>('asc');
  readonly loading = input(false);
  readonly skeletonRows = input(5);
  readonly caption = input('Tabela de registros');
  readonly emptyIcon = input('albums-outline');
  readonly emptyTitle = input('Nenhum registro encontrado');
  readonly emptyDescription = input('Ajuste os filtros ou crie um novo registro para iniciar.');
  readonly actionsLabel = input('Ações');
  readonly clickableRows = input(false);

  readonly cellTemplate = contentChild<TemplateRef<ApexTableCellContext<T>>>('cell');
  readonly actionsTemplate = contentChild<TemplateRef<ApexTableActionContext<T>>>('actions');

  readonly sortChange = output<ApexTableSortChange>();
  readonly rowClick = output<T>();

  skeletonIndexes(): number[] {
    return Array.from({ length: Math.max(1, this.skeletonRows()) }, (_, index) => index);
  }

  resolveTrackKey(row: T, index: number): string | number {
    const keyOrFn = this.rowKey();
    if (typeof keyOrFn === 'function') {
      return keyOrFn(row, index);
    }
    const candidate = getNestedValue(row as Record<string, unknown>, keyOrFn);
    if (typeof candidate === 'string' || typeof candidate === 'number') {
      return candidate;
    }
    return index;
  }

  toggleSort(key: string): void {
    const direction: 'asc' | 'desc' = this.sortKey() === key && this.sortDirection() === 'asc'
      ? 'desc'
      : 'asc';
    this.sortChange.emit({ key, direction });
  }

  ariaSortFor(key: string): 'ascending' | 'descending' | 'none' {
    if (this.sortKey() !== key) {
      return 'none';
    }
    return this.sortDirection() === 'asc' ? 'ascending' : 'descending';
  }

  sortIconFor(key: string): string {
    if (this.sortKey() !== key) {
      return 'swap-vertical-outline';
    }
    return this.sortDirection() === 'asc' ? 'chevron-up-outline' : 'chevron-down-outline';
  }

  formatValue(row: T, col: ApexTableColumn): string {
    const raw = getNestedValue(row as Record<string, unknown>, col.key);
    if (col.format === 'currency') {
      return currency(raw);
    }
    if (col.format === 'date') {
      return date(raw);
    }
    if (raw === null || raw === undefined || raw === '') {
      return '-';
    }
    return String(raw);
  }

  onRowClick(row: T): void {
    if (this.clickableRows()) {
      this.rowClick.emit(row);
    }
  }
}
