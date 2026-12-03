import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { formatCurrencyBrl } from '../../../core/formatters';
import {
  ContaFinanceiraRequest,
  ContaFinanceiraResponse,
  MovimentacaoFinanceiraResponse,
  TransferenciaInternaRequest
} from '../../../core/models';

@Component({
  selector: 'app-cash-flow-realizado-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-flow-realizado-tab.component.html',
  styleUrl: './cash-flow-shared.css'
})
export class CashFlowRealizadoTabComponent {
  @Input({ required: true }) podeEditar = false;
  @Input({ required: true }) contasFinanceiras: ContaFinanceiraResponse[] = [];
  @Input({ required: true }) movimentacoes: MovimentacaoFinanceiraResponse[] = [];
  @Input({ required: true }) novaContaForm!: ContaFinanceiraRequest;
  @Input({ required: true }) transferenciaForm!: TransferenciaInternaRequest;

  @Output() bootstrapContas = new EventEmitter<void>();
  @Output() criarConta = new EventEmitter<void>();
  @Output() transferir = new EventEmitter<void>();
  @Output() estornar = new EventEmitter<MovimentacaoFinanceiraResponse>();

  readonly formatCurrency = (value: number | null | undefined): string => formatCurrencyBrl(value);
}
