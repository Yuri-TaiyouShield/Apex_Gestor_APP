import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { formatCurrencyBrl } from '../../../core/formatters';
import {
  BaixaTituloFinanceiroRequest,
  ContaFinanceiraResponse,
  FluxoCaixaPrevistoItem,
  GerarParcelasRequest
} from '../../../core/models';

@Component({
  selector: 'app-cash-flow-previsto-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-flow-previsto-tab.component.html',
  styleUrl: './cash-flow-shared.css'
})
export class CashFlowPrevistoTabComponent {
  @Input({ required: true }) podeEditar = false;
  @Input({ required: true }) contasFinanceiras: ContaFinanceiraResponse[] = [];
  @Input({ required: true }) itensPrevistosFiltrados: FluxoCaixaPrevistoItem[] = [];
  @Input({ required: true }) itemSelecionadoBaixa: FluxoCaixaPrevistoItem | null = null;
  @Input({ required: true }) filtroNaturezaPrevisto: 'TODOS' | 'ENTRADA' | 'SAIDA' = 'TODOS';
  @Input({ required: true }) filtroPrazoPrevisto: 'TODOS' | 'A_VENCER' | 'VENCIDO' = 'TODOS';
  @Input({ required: true }) parcelasForm!: GerarParcelasRequest;
  @Input({ required: true }) baixaForm!: BaixaTituloFinanceiroRequest;

  @Output() gerarParcelas = new EventEmitter<void>();
  @Output() confirmarBaixa = new EventEmitter<void>();
  @Output() cancelarBaixa = new EventEmitter<void>();
  @Output() prepararBaixa = new EventEmitter<FluxoCaixaPrevistoItem>();
  @Output() filtroNaturezaChange = new EventEmitter<'TODOS' | 'ENTRADA' | 'SAIDA'>();
  @Output() filtroPrazoChange = new EventEmitter<'TODOS' | 'A_VENCER' | 'VENCIDO'>();

  readonly formatCurrency = (value: number | null | undefined): string => formatCurrencyBrl(value);
}
