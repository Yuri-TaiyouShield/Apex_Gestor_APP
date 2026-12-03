import { CommonModule } from '@angular/common';
import { Component, input, model, output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  Produto,
  SimulacaoPrecificacaoRequest,
  SimulacaoPrecificacaoResponse
} from '../../../core/models';
import { formatIndicatorCurrency, formatIndicatorPercent } from './indicators.constants';

@Component({
  selector: 'app-indicators-precificacao-tab',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './indicators-precificacao-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsPrecificacaoTabComponent {
  readonly produtosCatalogo = input.required<Produto[]>();
  readonly precifForm = input.required<SimulacaoPrecificacaoRequest>();
  readonly precificacaoResultado = input<SimulacaoPrecificacaoResponse | null>(null);
  readonly carregando = input<boolean>(false);
  readonly podeEditar = input<boolean>(false);

  readonly aplicarPrecoValor = model<number>(0);
  readonly aplicarPrecoJustificativa = model<string>('');

  readonly selecionarProduto = output<number | string | null | undefined>();
  readonly simular = output<void>();
  readonly aplicarPreco = output<number>();

  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatPercent = formatIndicatorPercent;
}
