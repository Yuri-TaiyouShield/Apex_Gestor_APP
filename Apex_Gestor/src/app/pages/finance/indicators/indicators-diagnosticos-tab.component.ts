import { CommonModule } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import {
  DiagnosticoAdministrativoItem,
  ParametroInteligenciaAdministrativa
} from '../../../core/models';
import { severidadeBadgeClass } from './indicators.constants';

@Component({
  selector: 'app-indicators-diagnosticos-tab',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './indicators-diagnosticos-tab.component.html',
  styleUrl: './indicators-shared.css'
})
export class IndicatorsDiagnosticosTabComponent {
  readonly diagnosticos = input.required<DiagnosticoAdministrativoItem[]>();
  readonly parametrosForm = input.required<ParametroInteligenciaAdministrativa>();
  readonly podeEditar = input<boolean>(false);

  readonly salvarParametros = output<void>();

  readonly severidadeBadgeClass = severidadeBadgeClass;
}
