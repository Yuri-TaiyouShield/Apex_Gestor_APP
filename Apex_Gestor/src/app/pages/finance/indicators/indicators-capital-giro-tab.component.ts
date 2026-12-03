import { CommonModule } from '@angular/common';
import { Component, input } from '@angular/core';

import { CapitalGiroPainel, PrazosCiclosPainel } from '../../../core/models';
import {
  formatIndicatorCurrency,
  formatIndicatorDaysOrNA,
  formatIndicatorPercent
} from './indicators.constants';

@Component({
  selector: 'app-indicators-capital-giro-tab',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './indicators-capital-giro-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsCapitalGiroTabComponent {
  readonly capitalGiro = input.required<CapitalGiroPainel>();
  readonly prazosCiclos = input.required<PrazosCiclosPainel>();

  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatPercent = formatIndicatorPercent;
  readonly formatDaysOrNA = formatIndicatorDaysOrNA;
}
