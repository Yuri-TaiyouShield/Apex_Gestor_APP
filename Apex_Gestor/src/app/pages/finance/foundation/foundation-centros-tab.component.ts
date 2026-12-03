import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonCheckbox,
  IonIcon,
  IonInput,
  IonSelect,
  IonSelectOption
} from '@ionic/angular/standalone';

import { CentroCustoResponse } from '../../../core/models';
import { ApexEmptyStateComponent } from '../../../shared/ui/empty-state/apex-empty-state.component';
import { ApexSearchBarComponent } from '../../../shared/ui/search-bar/apex-search-bar.component';
import { TIPO_CENTRO_CUSTO_OPTIONS } from './foundation.constants';

@Component({
  selector: 'app-foundation-centros-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardSubtitle,
    IonCardTitle,
    IonCheckbox,
    IonIcon,
    IonInput,
    IonSelect,
    IonSelectOption,
    ApexEmptyStateComponent,
    ApexSearchBarComponent
  ],
  templateUrl: './foundation-centros-tab.component.html',
  styleUrl: './foundation-shared.css'
})
export class FoundationCentrosTabComponent {
  @Input({ required: true }) canMutate = false;
  @Input({ required: true }) saving = false;
  @Input({ required: true }) centroSearch = '';
  @Input({ required: true }) centroSomenteAtivos = false;
  @Input({ required: true }) filteredCentros: CentroCustoResponse[] = [];
  @Input({ required: true }) editingCentroId: number | null = null;
  @Input({ required: true }) centroForm!: FormGroup;

  @Output() centroSearchChange = new EventEmitter<string>();
  @Output() toggleActiveFilter = new EventEmitter<boolean>();
  @Output() bootstrap = new EventEmitter<void>();
  @Output() resetForm = new EventEmitter<void>();
  @Output() save = new EventEmitter<void>();
  @Output() editCentro = new EventEmitter<CentroCustoResponse>();
  @Output() toggleStatus = new EventEmitter<CentroCustoResponse>();

  readonly tipoCentroCustoOptions = TIPO_CENTRO_CUSTO_OPTIONS;
}
