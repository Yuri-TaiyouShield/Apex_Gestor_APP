import { CommonModule } from '@angular/common';
import { Component, input, model } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { IndicadorDetalhado } from '../../../core/models';
import { confiabilidadeBadgeClass, formatIndicatorByUnit } from './indicators.constants';

@Component({
  selector: 'app-indicators-overview-tab',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './indicators-overview-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsOverviewTabComponent {
  readonly competencia = input.required<string>();
  readonly indicadores = input.required<IndicadorDetalhado[]>();
  readonly filtroCategoriaCatalogo = model<string>('TODAS');

  readonly confiabilidadeBadgeClass = confiabilidadeBadgeClass;
  readonly formatByUnit = formatIndicatorByUnit;
}
