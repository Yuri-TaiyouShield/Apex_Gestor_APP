import { Component, computed, input, signal } from '@angular/core';
import { ApexEmptyStateComponent } from '../empty-state/apex-empty-state.component';

export interface ApexForecastRangePoint {
  label: string;
  realista?: number | null;
  otimista?: number | null;
  pessimista?: number | null;
  personalizado?: number | null;
  orcado?: number | null;
  realizado?: number | null;
  fechado?: boolean;
}

interface PlottedForecastPoint {
  index: number;
  label: string;
  realista: number | null;
  otimista: number | null;
  pessimista: number | null;
  orcado: number | null;
  realizado: number | null;
  x: number;
  yRealista: number | null;
  yOtimista: number | null;
  yPessimista: number | null;
  yOrcado: number | null;
  yRealizado: number | null;
}

@Component({
  selector: 'apex-forecast-range-chart',
  standalone: true,
  imports: [ApexEmptyStateComponent],
  template: `
    @if (!hasRenderableData()) {
      <apex-empty-state
        icon="trending-up-outline"
        title="Sem pontos numéricos para o gráfico"
        description="Não há valores projetados suficientes (ou a série possui dados insuficientes)."
      ></apex-empty-state>
    } @else {
      <figure class="fc-chart-shell" role="group" [attr.aria-label]="ariaTitle()">
        <div class="fc-legend">
          <span class="leg-item">
            <span class="leg-dot leg-cone"></span>
            Faixa Pessimista–Otimista
          </span>
          <span class="leg-item">
            <span class="leg-line leg-realista"></span>
            {{ primaryLabel() }}
          </span>
          <span class="leg-item">
            <span class="leg-line leg-orcado"></span>
            Orçado Aprovado
          </span>
          <span class="leg-item">
            <span class="leg-dot leg-realizado"></span>
            Realizado
          </span>
          @if (activePoint(); as hovered) {
            <span class="leg-active" aria-live="polite">
              {{ hovered.label }} · Base: {{ formatMoney(hovered.realista) }}
              @if (hovered.orcado !== null) {
                · Orç.: {{ formatMoney(hovered.orcado) }}
              }
              @if (hovered.realizado !== null) {
                · Real.: {{ formatMoney(hovered.realizado) }}
              }
            </span>
          }
        </div>

        <div class="fc-svg-wrap">
          <svg
            [attr.viewBox]="'0 0 ' + viewWidth + ' ' + viewHeight"
            class="fc-svg"
            role="img"
            [attr.aria-label]="ariaTitle()"
            preserveAspectRatio="xMidYMid meet"
          >
            <defs>
              <linearGradient [attr.id]="coneGradId" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="var(--apex-brand-primary)" stop-opacity="0.20"></stop>
                <stop offset="100%" stop-color="var(--apex-brand-cyan)" stop-opacity="0.06"></stop>
              </linearGradient>
            </defs>

            @for (tick of yTicks(); track tick.y) {
              <line
                [attr.x1]="padLeft"
                [attr.y1]="tick.y"
                [attr.x2]="viewWidth - padRight"
                [attr.y2]="tick.y"
                class="grid-line"
              />
              <text
                [attr.x]="padLeft - 8"
                [attr.y]="tick.y + 4"
                text-anchor="end"
                class="axis-label"
              >
                {{ tick.label }}
              </text>
            }

            @if (zeroY(); as zy) {
              <line
                [attr.x1]="padLeft"
                [attr.y1]="zy"
                [attr.x2]="viewWidth - padRight"
                [attr.y2]="zy"
                class="zero-line"
              />
            }

            @if (conePath(); as coneD) {
              <path [attr.d]="coneD" [attr.fill]="'url(#' + coneGradId + ')'" stroke="none" />
            }

            @if (orcadoPath(); as orcD) {
              <path
                [attr.d]="orcD"
                fill="none"
                stroke="var(--apex-status-warning)"
                stroke-width="2"
                stroke-dasharray="6 4"
              />
            }

            @if (realistaPath(); as realD) {
              <path
                [attr.d]="realD"
                fill="none"
                stroke="var(--apex-brand-primary)"
                stroke-width="3"
                stroke-linecap="round"
                stroke-linejoin="round"
              />
            }

            @if (realizadoPath(); as actD) {
              <path
                [attr.d]="actD"
                fill="none"
                stroke="var(--apex-status-success)"
                stroke-width="2.5"
                stroke-linecap="round"
              />
            }

            @if (activePoint(); as ap) {
              <line
                [attr.x1]="ap.x"
                [attr.y1]="padTop"
                [attr.x2]="ap.x"
                [attr.y2]="baselineY"
                class="focus-guide"
              />
            }

            @for (pt of plotted(); track pt.index) {
              <g
                class="pt-group"
                tabindex="0"
                role="button"
                [attr.aria-label]="pt.label + ': Forecast ' + formatMoney(pt.realista)"
                (mouseenter)="activeIndex.set(pt.index)"
                (mouseleave)="activeIndex.set(null)"
                (focus)="activeIndex.set(pt.index)"
                (blur)="activeIndex.set(null)"
                (keydown.enter)="toggleActive(pt.index)"
                (keydown.space)="toggleActive(pt.index); $event.preventDefault()"
              >
                @if (pt.yRealista !== null) {
                  <circle
                    [attr.cx]="pt.x"
                    [attr.cy]="pt.yRealista"
                    [attr.r]="activeIndex() === pt.index ? 5.5 : 3.5"
                    class="dot-realista"
                  />
                }
                @if (pt.yRealizado !== null) {
                  <circle
                    [attr.cx]="pt.x"
                    [attr.cy]="pt.yRealizado"
                    [attr.r]="activeIndex() === pt.index ? 5.5 : 3.5"
                    class="dot-realizado"
                  />
                }
                @if (shouldShowXLabel(pt.index)) {
                  <text
                    [attr.x]="pt.x"
                    [attr.y]="viewHeight - 8"
                    text-anchor="middle"
                    class="axis-label"
                  >
                    {{ pt.label }}
                  </text>
                }
              </g>
            }
          </svg>
        </div>

        <table class="apex-sr-only">
          <caption>{{ ariaTitle() }}</caption>
          <thead>
            <tr>
              <th scope="col">Período</th>
              <th scope="col">{{ primaryLabel() }}</th>
              <th scope="col">Pessimista</th>
              <th scope="col">Otimista</th>
              <th scope="col">Orçado</th>
              <th scope="col">Realizado</th>
            </tr>
          </thead>
          <tbody>
            @for (pt of plotted(); track pt.index) {
              <tr>
                <td>{{ pt.label }}</td>
                <td>{{ formatMoney(pt.realista) }}</td>
                <td>{{ formatMoney(pt.pessimista) }}</td>
                <td>{{ formatMoney(pt.otimista) }}</td>
                <td>{{ formatMoney(pt.orcado) }}</td>
                <td>{{ formatMoney(pt.realizado) }}</td>
              </tr>
            }
          </tbody>
        </table>
      </figure>
    }
  `,
  styles: [`
    .fc-chart-shell {
      display: grid;
      gap: 10px;
      margin: 0;
    }

    .fc-legend {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
      font-size: 0.78rem;
      font-weight: 600;
      color: var(--apex-text-muted);
    }

    .leg-item {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }

    .leg-dot {
      width: 10px;
      height: 10px;
      border-radius: 999px;
      display: inline-block;
    }

    .leg-cone {
      background: color-mix(in srgb, var(--apex-brand-primary) 28%, transparent);
      border: 1px solid color-mix(in srgb, var(--apex-brand-primary) 50%, transparent);
    }

    .leg-realizado {
      background: var(--apex-status-success);
    }

    .leg-line {
      width: 16px;
      height: 3px;
      border-radius: 2px;
      display: inline-block;
    }

    .leg-realista {
      background: var(--apex-brand-primary);
    }

    .leg-orcado {
      border-top: 2px dashed var(--apex-status-warning);
      height: 0;
    }

    .leg-active {
      margin-left: auto;
      padding: 2px 10px;
      border-radius: 999px;
      background: var(--apex-bg-surface-subtle);
      color: var(--apex-text-primary);
      border: 1px solid var(--apex-border-subtle);
      font-variant-numeric: tabular-nums;
    }

    .fc-svg-wrap {
      width: 100%;
      overflow: hidden;
    }

    .fc-svg {
      width: 100%;
      height: auto;
      display: block;
    }

    .grid-line {
      stroke: var(--apex-border-subtle);
      stroke-width: 1;
      stroke-dasharray: 3 4;
    }

    .zero-line {
      stroke: var(--apex-text-muted);
      stroke-width: 1;
      opacity: 0.55;
    }

    .focus-guide {
      stroke: var(--apex-brand-primary);
      stroke-width: 1;
      stroke-dasharray: 4 3;
      opacity: 0.65;
    }

    .axis-label {
      fill: var(--apex-text-muted);
      font-size: 10.5px;
      font-variant-numeric: tabular-nums;
    }

    .pt-group {
      cursor: pointer;
      outline: none;
    }

    .pt-group:focus-visible .dot-realista {
      stroke: var(--apex-text-primary);
      stroke-width: 2.5;
    }

    .dot-realista {
      fill: var(--apex-brand-primary);
      stroke: var(--apex-bg-surface);
      stroke-width: 1.5;
    }

    .dot-realizado {
      fill: var(--apex-status-success);
      stroke: var(--apex-bg-surface);
      stroke-width: 1.5;
    }

    .apex-sr-only {
      position: absolute;
      width: 1px;
      height: 1px;
      padding: 0;
      margin: -1px;
      overflow: hidden;
      clip: rect(0, 0, 0, 0);
      white-space: nowrap;
      border: 0;
    }
  `]
})
export class ApexForecastRangeChartComponent {
  readonly points = input<ApexForecastRangePoint[]>([]);
  readonly ariaTitle = input<string>('Série de Forecast com Cone de Cenários');
  readonly primaryLabel = input<string>('Forecast Realista');

  readonly activeIndex = signal<number | null>(null);
  readonly coneGradId = `fcCone_${Math.random().toString(36).slice(2, 8)}`;

  readonly viewWidth = 680;
  readonly viewHeight = 250;
  readonly padLeft = 66;
  readonly padRight = 20;
  readonly padTop = 18;
  readonly baselineY = 216;
  readonly plotHeight = this.baselineY - this.padTop;

  private readonly bounds = computed(() => {
    const nums: number[] = [];
    for (const p of this.points()) {
      for (const candidate of [p.realista, p.otimista, p.pessimista, p.personalizado, p.orcado, p.realizado]) {
        if (typeof candidate === 'number' && Number.isFinite(candidate)) {
          nums.push(candidate);
        }
      }
    }
    if (!nums.length) {
      return null;
    }
    let minVal = Math.min(...nums, 0);
    let maxVal = Math.max(...nums);
    if (maxVal === minVal) {
      maxVal = minVal + 100;
    }
    const span = maxVal - minVal;
    minVal = minVal < 0 ? minVal - span * 0.08 : 0;
    maxVal = maxVal + span * 0.08;
    return { minVal, maxVal };
  });

  readonly hasRenderableData = computed(() => this.bounds() !== null && this.points().length > 0);

  readonly plotted = computed<PlottedForecastPoint[]>(() => {
    const b = this.bounds();
    const pts = this.points();
    if (!b || !pts.length) {
      return [];
    }
    const plotW = this.viewWidth - this.padLeft - this.padRight;
    const n = pts.length;
    const toY = (val: number | null | undefined): number | null => {
      if (typeof val !== 'number' || !Number.isFinite(val)) {
        return null;
      }
      const ratio = (val - b.minVal) / (b.maxVal - b.minVal);
      return this.baselineY - ratio * this.plotHeight;
    };

    return pts.map((p, index) => {
      const x = n === 1
        ? this.padLeft + plotW / 2
        : this.padLeft + (index * plotW) / (n - 1);
      return {
        index,
        label: p.label,
        realista: p.realista ?? null,
        otimista: p.otimista ?? null,
        pessimista: p.pessimista ?? null,
        orcado: p.orcado ?? null,
        realizado: p.realizado ?? null,
        x,
        yRealista: toY(p.realista),
        yOtimista: toY(p.otimista),
        yPessimista: toY(p.pessimista),
        yOrcado: toY(p.orcado),
        yRealizado: toY(p.realizado)
      };
    });
  });

  readonly activePoint = computed<PlottedForecastPoint | null>(() => {
    const idx = this.activeIndex();
    const pts = this.plotted();
    if (idx === null || idx < 0 || idx >= pts.length) {
      return null;
    }
    return pts[idx];
  });

  readonly zeroY = computed<number | null>(() => {
    const b = this.bounds();
    if (!b || b.minVal >= 0 || b.maxVal <= 0) {
      return null;
    }
    const ratio = (0 - b.minVal) / (b.maxVal - b.minVal);
    return this.baselineY - ratio * this.plotHeight;
  });

  readonly yTicks = computed(() => {
    const b = this.bounds();
    if (!b) {
      return [];
    }
    const ticks: Array<{ y: number; label: string }> = [];
    for (let i = 0; i <= 4; i++) {
      const ratio = i / 4;
      const val = b.minVal + ratio * (b.maxVal - b.minVal);
      const y = this.baselineY - ratio * this.plotHeight;
      ticks.push({ y, label: this.formatCompact(val) });
    }
    return ticks;
  });

  readonly conePath = computed(() => {
    const valid = this.plotted().filter((p) => p.yOtimista !== null && p.yPessimista !== null);
    if (valid.length < 2) {
      return '';
    }
    const upper = valid.map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.yOtimista!.toFixed(1)}`);
    const lower = [...valid].reverse().map((p) => `L ${p.x.toFixed(1)} ${p.yPessimista!.toFixed(1)}`);
    return [...upper, ...lower, 'Z'].join(' ');
  });

  readonly realistaPath = computed(() => this.buildLinePath(this.plotted().map((p) => ({ x: p.x, y: p.yRealista }))));
  readonly orcadoPath = computed(() => this.buildLinePath(this.plotted().map((p) => ({ x: p.x, y: p.yOrcado }))));
  readonly realizadoPath = computed(() => this.buildLinePath(this.plotted().map((p) => ({ x: p.x, y: p.yRealizado }))));

  shouldShowXLabel(index: number): boolean {
    const total = this.plotted().length;
    if (total <= 8) {
      return true;
    }
    return index === 0 || index === total - 1 || index % 2 === 0;
  }

  toggleActive(index: number): void {
    this.activeIndex.set(this.activeIndex() === index ? null : index);
  }

  formatMoney(value: number | null | undefined): string {
    if (typeof value !== 'number' || !Number.isFinite(value)) {
      return 'N/D';
    }
    return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 }).format(value);
  }

  private formatCompact(val: number): string {
    const abs = Math.abs(val);
    const sign = val < 0 ? '-' : '';
    if (abs >= 1_000_000) {
      return `${sign}${(abs / 1_000_000).toFixed(1)}M`;
    }
    if (abs >= 1_000) {
      return `${sign}${(abs / 1_000).toFixed(0)}k`;
    }
    return `${sign}${abs.toFixed(0)}`;
  }

  private buildLinePath(coords: Array<{ x: number; y: number | null }>): string {
    const segments: string[] = [];
    let drawing = false;
    for (const c of coords) {
      if (c.y === null) {
        drawing = false;
        continue;
      }
      segments.push(`${drawing ? 'L' : 'M'} ${c.x.toFixed(1)} ${c.y.toFixed(1)}`);
      drawing = true;
    }
    return segments.join(' ');
  }
}
