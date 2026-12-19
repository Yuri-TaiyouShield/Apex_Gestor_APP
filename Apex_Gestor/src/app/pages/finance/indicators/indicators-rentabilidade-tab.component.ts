import { CommonModule } from '@angular/common';
import { Component, input } from '@angular/core';

import { RentabilidadePainel } from '../../../core/models';
import {
  formatIndicatorCurrency,
  formatIndicatorPercent,
  rentabilidadeBadgeClass
} from './indicators.constants';

@Component({
  selector: 'app-indicators-rentabilidade-tab',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './indicators-rentabilidade-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsRentabilidadeTabComponent {
  readonly rentabilidade = input.required<RentabilidadePainel>();

  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatPercent = formatIndicatorPercent;
  readonly rentabilidadeBadgeClass = rentabilidadeBadgeClass;
}
