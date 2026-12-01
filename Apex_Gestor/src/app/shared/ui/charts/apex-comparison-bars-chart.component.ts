import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';

import { ApexEmptyStateComponent } from '../empty-state/apex-empty-state.component';
import { ApexSkeletonComponent } from '../skeleton/apex-skeleton.component';
import { computeNiceMax } from './chart-geometry';

export interface ApexComparisonBarItem {
  label: string;
  orcado: number;
  realizado: number;
  projetado?: number;
}

interface BarGroupLayout {
  label: string;
  orcado: number;
  realizado: number;
  projetado: number;
  centerX: number;
  xOrcado: number;
  yOrcado: number;
  hOrcado: number;
  xRealizado: number;
  yRealizado: number;
  hRealizado: number;
  xProjetado: number;
  yProjetado: number;
  hProjetado: number;
  barWidth: number;
}

@Component({
  selector: 'apex-comparison-bars-chart',
  standalone: true,
  imports: [ApexEmptyStateComponent, ApexSkeletonComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (loading()) {
      <div class="chart-skeleton" aria-busy="true" aria-label="Carregando comparativo orçado versus realizado">
        <apex-skeleton height="230px" radius="var(--apex-radius-md)"></apex-skeleton>
      </div>
    } @else if (!items().length) {
      <apex-empty-state
        icon="bar-chart-outline"
        [title]="emptyTitle()"
        [description]="emptyDescription()"
      ></apex-empty-state>
    } @else {
      <figure class="comp-shell">
        <div class="comp-legend" aria-label="Legenda do gráfico comparativo">
          <span class="leg-item"><i class="swatch swatch-orcado"></i>{{ orcadoLabel() }}</span>
          <span class="leg-item"><i class="swatch swatch-realizado"></i>{{ realizadoLabel() }}</span>
          @if (showProjected()) {
            <span class="leg-item"><i class="swatch swatch-projetado"></i>{{ projetadoLabel() }}</span>
          }
        </div>

        <div class="comp-wrap">
          @if (activeGroup(); as active) {
            <div class="comp-tooltip" [style.left.%]="tooltipLeftPercent(active.centerX)" role="status">
              <strong>{{ active.label }}</strong>
              <span>{{ orcadoLabel() }}: {{ formatMoney(active.orcado) }}</span>
              <span>{{ realizadoLabel() }}: {{ formatMoney(active.realizado) }}</span>
              @if (showProjected()) {
                <span>{{ projetadoLabel() }}: {{ formatMoney(active.projetado) }}</span>
              }
            </div>
          }

          <svg
            class="comp-svg"
            [attr.viewBox]="'0 0 ' + viewWidth + ' ' + viewHeight"
            role="img"
            [attr.aria-label]="ariaTitle()"
          >
            <title>{{ ariaTitle() }}</title>

            @for (tick of yTicks(); track tick.y) {
              <line
                [attr.x1]="padLeft"
                [attr.y1]="tick.y"
                [attr.x2]="viewWidth - padRight"
                [attr.y2]="tick.y"
                class="grid-line"
              />
              <text [attr.x]="padLeft - 8" [attr.y]="tick.y + 4" text-anchor="end" class="axis-label">
                {{ tick.label }}
              </text>
            }

            @for (grp of groups(); track grp.label; let i = $index) {
              <g
                class="bar-group"
                tabindex="0"
                [attr.aria-label]="grp.label + ': ' + orcadoLabel() + ' ' + formatMoney(grp.orcado) + ', ' + realizadoLabel() + ' ' + formatMoney(grp.realizado)"
                [class.active]="activeIndex() === i"
                (mouseenter)="setActive(i)"
                (mouseleave)="clearActive()"
                (focus)="setActive(i)"
                (blur)="clearActive()"
                (keydown.enter)="toggleActive(i)"
                (keydown.space)="toggleActive(i); $event.preventDefault()"
                (click)="toggleActive(i)"
              >
                <rect
                  [attr.x]="grp.xOrcado"
                  [attr.y]="grp.yOrcado"
                  [attr.width]="grp.barWidth"
                  [attr.height]="grp.hOrcado"
                  rx="4"
                  class="bar-orcado"
                />
                <rect
                  [attr.x]="grp.xRealizado"
                  [attr.y]="grp.yRealizado"
                  [attr.width]="grp.barWidth"
                  [attr.height]="grp.hRealizado"
                  rx="4"
                  class="bar-realizado"
                />
                @if (showProjected()) {
                  <rect
                    [attr.x]="grp.xProjetado"
                    [attr.y]="grp.yProjetado"
                    [attr.width]="grp.barWidth"
                    [attr.height]="grp.hProjetado"
                    rx="4"
                    class="bar-projetado"
                  />
                }
                <text
                  [attr.x]="grp.centerX"
                  [attr.y]="viewHeight - 10"
                  text-anchor="middle"
                  class="axis-label"
                >
                  {{ grp.label }}
                </text>
              </g>
            }
          </svg>
        </div>

        <table class="apex-sr-only">
          <caption>{{ ariaTitle() }}</caption>
          <thead>
            <tr>
              <th scope="col">Período</th>
              <th scope="col">{{ orcadoLabel() }}</th>
              <th scope="col">{{ realizadoLabel() }}</th>
              @if (showProjected()) {
                <th scope="col">{{ projetadoLabel() }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (grp of groups(); track grp.label) {
              <tr>
                <td>{{ grp.label }}</td>
                <td>{{ formatMoney(grp.orcado) }}</td>
                <td>{{ formatMoney(grp.realizado) }}</td>
                @if (showProjected()) {
                  <td>{{ formatMoney(grp.projetado) }}</td>
                }
              </tr>
            }
          </tbody>
        </table>
      </figure>
    }
  `,
  styles: [`
    .comp-shell {
      display: grid;
      gap: 10px;
      margin: 0;
    }

    .comp-legend {
      display: flex;
      flex-wrap: wrap;
      gap: 14px;
      font-size: 0.78rem;
      font-weight: 600;
      color: var(--apex-text-muted);
    }

    .leg-item {
      align-items: center;
      display: inline-flex;
      gap: 6px;
    }

    .swatch {
      border-radius: 4px;
      display: inline-block;
      height: 10px;
      width: 10px;
    }

    .swatch-orcado, .bar-orcado {
      background: var(--apex-brand-primary, #1d4ed8);
      fill: var(--apex-brand-primary, #1d4ed8);
    }

    .swatch-realizado, .bar-realizado {
      background: var(--apex-status-success, #059669);
      fill: var(--apex-status-success, #059669);
    }

    .swatch-projetado, .bar-projetado {
      background: var(--apex-status-warning, #d97706);
      fill: var(--apex-status-warning, #d97706);
      opacity: 0.85;
    }

    .comp-wrap {
      position: relative;
      width: 100%;
    }

    .comp-svg {
      display: block;
      height: auto;
      max-height: 290px;
      width: 100%;
    }

    .grid-line {
      stroke: var(--apex-border-subtle);
      stroke-dasharray: 4 4;
      stroke-width: 1;
    }

    .axis-label {
      fill: var(--apex-text-muted);
      font-family: var(--apex-font-sans);
      font-size: 11px;
      font-weight: 600;
    }

    .bar-group {
      cursor: pointer;
      transition: opacity var(--apex-duration-fast, 120ms) ease;
    }

    .bar-group:hover, .bar-group.active {
      opacity: 0.88;
    }

    .comp-tooltip {
      background: var(--apex-bg-elevated, var(--apex-bg-surface));
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      box-shadow: var(--apex-shadow-md);
      color: var(--apex-text-primary);
      display: grid;
      font-size: 0.75rem;
      gap: 2px;
      min-width: 170px;
      padding: 8px 10px;
      pointer-events: none;
      position: absolute;
      top: 6px;
      transform: translateX(-50%);
      z-index: 5;
    }
  `]
})
export class ApexComparisonBarsChartComponent {
  readonly items = input<readonly ApexComparisonBarItem[]>([]);
  readonly loading = input(false);
  readonly showProjected = input(true);
  readonly orcadoLabel = input('Orçado');
  readonly realizadoLabel = input('Realizado');
  readonly projetadoLabel = input('Projetado');
  readonly ariaTitle = input('Comparativo mensal orçado versus realizado');
  readonly emptyTitle = input('Sem série orçamentária');
  readonly emptyDescription = input('Selecione um orçamento com itens lançados para exibir o comparativo.');

  readonly activeIndex = signal<number | null>(null);

  readonly viewWidth = 680;
  readonly viewHeight = 250;
  readonly padLeft = 64;
  readonly padRight = 18;
  readonly padTop = 18;
  readonly padBottom = 34;

  readonly plotWidth = this.viewWidth - this.padLeft - this.padRight;
  readonly plotHeight = this.viewHeight - this.padTop - this.padBottom;
  readonly baselineY = this.padTop + this.plotHeight;

  readonly maxNice = computed(() => {
    const data = this.items();
    const vals = data.flatMap((d) => [d.orcado, d.realizado, this.showProjected() ? (d.projetado ?? 0) : 0]);
    return computeNiceMax(Math.max(100, ...vals));
  });

  readonly yTicks = computed(() => {
    const maxVal = this.maxNice();
    const steps = 4;
    const ticks: Array<{ y: number; label: string }> = [];
    for (let i = 0; i <= steps; i++) {
      const value = (maxVal / steps) * i;
      const y = this.baselineY - (value / maxVal) * this.plotHeight;
      ticks.push({ y, label: this.compactMoney(value) });
    }
    return ticks;
  });

  readonly groups = computed<BarGroupLayout[]>(() => {
    const list = this.items();
    if (!list.length) {
      return [];
    }
    const maxVal = this.maxNice();
    const bandWidth = this.plotWidth / list.length;
    const seriesCount = this.showProjected() ? 3 : 2;
    const gap = 4;
    const maxBarWidth = Math.max(8, Math.min(22, (bandWidth * 0.72 - gap * (seriesCount - 1)) / seriesCount));
    const groupWidth = maxBarWidth * seriesCount + gap * (seriesCount - 1);

    return list.map((item, idx) => {
      const centerX = this.padLeft + bandWidth * idx + bandWidth / 2;
      const startX = centerX - groupWidth / 2;
      const calcHeight = (val: number) => Math.max(2, (Math.max(0, val) / maxVal) * this.plotHeight);

      const hOrc = item.orcado > 0 ? calcHeight(item.orcado) : 0;
      const hReal = item.realizado > 0 ? calcHeight(item.realizado) : 0;
      const proj = item.projetado ?? 0;
      const hProj = this.showProjected() && proj > 0 ? calcHeight(proj) : 0;

      return {
        label: item.label,
        orcado: item.orcado,
        realizado: item.realizado,
        projetado: proj,
        centerX,
        xOrcado: startX,
        yOrcado: this.baselineY - hOrc,
        hOrcado: hOrc,
        xRealizado: startX + maxBarWidth + gap,
        yRealizado: this.baselineY - hReal,
        hRealizado: hReal,
        xProjetado: startX + (maxBarWidth + gap) * 2,
        yProjetado: this.baselineY - hProj,
        hProjetado: hProj,
        barWidth: maxBarWidth
      };
    });
  });

  readonly activeGroup = computed(() => {
    const idx = this.activeIndex();
    const list = this.groups();
    return idx !== null && idx >= 0 && idx < list.length ? list[idx] : null;
  });

  setActive(index: number): void {
    this.activeIndex.set(index);
  }

  toggleActive(index: number): void {
    this.activeIndex.set(this.activeIndex() === index ? null : index);
  }

  clearActive(): void {
    this.activeIndex.set(null);
  }

  tooltipLeftPercent(x: number): number {
    return Math.min(82, Math.max(18, (x / this.viewWidth) * 100));
  }

  formatMoney(value: number): string {
    return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(value ?? 0);
  }

  private compactMoney(value: number): string {
    if (value >= 1_000_000) {
      return `${(value / 1_000_000).toFixed(1)}M`;
    }
    if (value >= 1_000) {
      return `${(value / 1_000).toFixed(0)}k`;
    }
    return `${Math.round(value)}`;
  }
}
