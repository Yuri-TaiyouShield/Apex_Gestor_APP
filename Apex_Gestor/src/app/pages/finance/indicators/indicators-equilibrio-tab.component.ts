import { CommonModule } from '@angular/common';
import { Component, input } from '@angular/core';

import { PontoEquilibrioPainel } from '../../../core/models';
import {
  confiabilidadeBadgeClass,
  formatIndicatorCurrency,
  formatIndicatorCurrencyOrNA,
  formatIndicatorPercent,
  formatIndicatorPercentOrNA,
  formatIndicatorUnitsOrNA
} from './indicators.constants';

@Component({
  selector: 'app-indicators-equilibrio-tab',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './indicators-equilibrio-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsEquilibrioTabComponent {
  readonly pontoEquilibrio = input.required<PontoEquilibrioPainel>();

  readonly confiabilidadeBadgeClass = confiabilidadeBadgeClass;
  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatCurrencyOrNA = formatIndicatorCurrencyOrNA;
  readonly formatPercent = formatIndicatorPercent;
  readonly formatPercentOrNA = formatIndicatorPercentOrNA;
  readonly formatUnitsOrNA = formatIndicatorUnitsOrNA;
}
