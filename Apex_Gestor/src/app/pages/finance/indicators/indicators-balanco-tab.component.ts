import { CommonModule } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  BalancoPatrimonialGerencialRequest,
  LiquidezEndividamentoPainel
} from '../../../core/models';
import {
  confiabilidadeBadgeClass,
  formatIndicatorIndexOrNA,
  formatIndicatorPercentOrNA
} from './indicators.constants';

@Component({
  selector: 'app-indicators-balanco-tab',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './indicators-balanco-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsBalancoTabComponent {
  readonly liquidezEndividamento = input.required<LiquidezEndividamentoPainel>();
  readonly balancoForm = input.required<BalancoPatrimonialGerencialRequest>();
  readonly podeEditar = input<boolean>(false);

  readonly salvarBalanco = output<void>();

  readonly confiabilidadeBadgeClass = confiabilidadeBadgeClass;
  readonly formatIndexOrNA = formatIndicatorIndexOrNA;
  readonly formatPercentOrNA = formatIndicatorPercentOrNA;
}
