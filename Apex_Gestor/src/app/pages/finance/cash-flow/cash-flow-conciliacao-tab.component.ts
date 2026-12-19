import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { formatCurrencyBrl } from '../../../core/formatters';
import {
  ConciliacaoItemResponse,
  ConciliacaoResumoResponse,
  ContaFinanceiraResponse,
  ImportacaoExtratoRequest,
  StatusConciliacaoFinanceira
} from '../../../core/models';

@Component({
  selector: 'app-cash-flow-conciliacao-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-flow-conciliacao-tab.component.html',
  styleUrl: './cash-flow-shared.css'
})
export class CashFlowConciliacaoTabComponent {
  @Input({ required: true }) podeEditar = false;
  @Input({ required: true }) contasFinanceiras: ContaFinanceiraResponse[] = [];
  @Input({ required: true }) conciliacao: ConciliacaoResumoResponse | null = null;
  @Input({ required: true }) importacaoForm!: ImportacaoExtratoRequest;

  @Output() importarExtrato = new EventEmitter<void>();
  @Output() resolverManual = new EventEmitter<{
    item: ConciliacaoItemResponse;
    novoStatus: StatusConciliacaoFinanceira;
  }>();

  readonly formatCurrency = (value: number | null | undefined): string => formatCurrencyBrl(value);
}
