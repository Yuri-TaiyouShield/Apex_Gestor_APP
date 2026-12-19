import { CommonModule } from '@angular/common';
import { Component, input, model, output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  InvestimentosRetornoPainel,
  SimulacaoInvestimentoRequest
} from '../../../core/models';
import {
  formatIndicatorCurrency,
  formatIndicatorCurrencyOrNA,
  formatIndicatorPercentOrNA
} from './indicators.constants';

@Component({
  selector: 'app-indicators-investimentos-tab',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './indicators-investimentos-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsInvestimentosTabComponent {
  readonly investimentosRetorno = input.required<InvestimentosRetornoPainel>();
  readonly investimentoForm = input.required<SimulacaoInvestimentoRequest>();
  readonly investimentoResultado = input<InvestimentosRetornoPainel | null>(null);
  readonly fluxosProjetoTexto = model<string>('3000, 3500, 4000, 4500');

  readonly simularInvestimento = output<void>();

  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatCurrencyOrNA = formatIndicatorCurrencyOrNA;
  readonly formatPercentOrNA = formatIndicatorPercentOrNA;
}
