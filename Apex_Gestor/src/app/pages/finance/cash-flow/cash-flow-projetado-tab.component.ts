import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { formatCurrencyBrl } from '../../../core/formatters';
import { FluxoCaixaCenarioProjecao, FluxoCaixaSimulacaoRequest } from '../../../core/models';

@Component({
  selector: 'app-cash-flow-projetado-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-flow-projetado-tab.component.html',
  styleUrl: './cash-flow-shared.css'
})
export class CashFlowProjetadoTabComponent {
  @Input({ required: true }) simulacaoAtiva = false;
  @Input({ required: true }) filtroCenarioProjecao: 'TODOS' | 'OTIMISTA' | 'REALISTA' | 'PESSIMISTA' = 'TODOS';
  @Input({ required: true }) cenariosFiltrados: FluxoCaixaCenarioProjecao[] = [];
  @Input({ required: true }) simulacaoForm!: FluxoCaixaSimulacaoRequest;

  @Output() executarSimulacao = new EventEmitter<void>();
  @Output() limparSimulacao = new EventEmitter<void>();
  @Output() filtroCenarioChange = new EventEmitter<'TODOS' | 'OTIMISTA' | 'REALISTA' | 'PESSIMISTA'>();

  readonly formatCurrency = (value: number | null | undefined): string => formatCurrencyBrl(value);
}
