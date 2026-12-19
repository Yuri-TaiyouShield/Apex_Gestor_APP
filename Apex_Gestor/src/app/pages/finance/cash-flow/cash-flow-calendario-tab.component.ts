import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

import { formatCurrencyBrl } from '../../../core/formatters';
import { FluxoCaixaDiaCalendario } from '../../../core/models';

@Component({
  selector: 'app-cash-flow-calendario-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule],
  templateUrl: './cash-flow-calendario-tab.component.html',
  styleUrl: './cash-flow-shared.css'
})
export class CashFlowCalendarioTabComponent {
  @Input({ required: true }) calendario: FluxoCaixaDiaCalendario[] = [];

  readonly formatCurrency = (value: number | null | undefined): string => formatCurrencyBrl(value);
}
