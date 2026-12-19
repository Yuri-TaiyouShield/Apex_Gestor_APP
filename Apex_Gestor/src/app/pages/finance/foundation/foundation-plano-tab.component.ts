import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  IonBadge,
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonCheckbox,
  IonIcon,
  IonInput,
  IonItem,
  IonLabel,
  IonSegment,
  IonSegmentButton,
  IonSelect,
  IonSelectOption
} from '@ionic/angular/standalone';

import { PlanoContasResponse } from '../../../core/models';
import { ApexEmptyStateComponent } from '../../../shared/ui/empty-state/apex-empty-state.component';
import { ApexSearchBarComponent } from '../../../shared/ui/search-bar/apex-search-bar.component';
import { ApexStatusBadgeComponent } from '../../../shared/ui/status-badge/apex-status-badge.component';
import {
  CLASSIFICACAO_CUSTO_OPTIONS,
  FlattenedAccountNode,
  GRUPO_DRE_OPTIONS,
  NATUREZA_OPTIONS,
  PlanoGroupBlock,
  PlanoViewMode,
  TIPO_CONTA_OPTIONS,
  grupoDreLabel
} from './foundation.constants';

@Component({
  selector: 'app-foundation-plano-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    IonBadge,
    IonButton,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardSubtitle,
    IonCardTitle,
    IonCheckbox,
    IonIcon,
    IonInput,
    IonItem,
    IonLabel,
    IonSegment,
    IonSegmentButton,
    IonSelect,
    IonSelectOption,
    ApexEmptyStateComponent,
    ApexSearchBarComponent,
    ApexStatusBadgeComponent
  ],
  templateUrl: './foundation-plano-tab.component.html',
  styleUrl: './foundation-shared.css'
})
export class FoundationPlanoTabComponent {
  @Input({ required: true }) canMutate = false;
  @Input({ required: true }) saving = false;
  @Input({ required: true }) planoSearch = '';
  @Input({ required: true }) planoViewMode: PlanoViewMode = 'grouped';
  @Input({ required: true }) planoSomenteAtivos = false;
  @Input({ required: true }) filteredPlanoCount = 0;
  @Input({ required: true }) filteredTreeNodes: FlattenedAccountNode[] = [];
  @Input({ required: true }) groupedPlanoContas: PlanoGroupBlock[] = [];
  @Input({ required: true }) planoContas: PlanoContasResponse[] = [];
  @Input({ required: true }) editingPlanoId: number | null = null;
  @Input({ required: true }) planoForm!: FormGroup;

  @Output() planoSearchChange = new EventEmitter<string>();
  @Output() viewModeChange = new EventEmitter<unknown>();
  @Output() toggleActiveFilter = new EventEmitter<boolean>();
  @Output() bootstrap = new EventEmitter<void>();
  @Output() resetForm = new EventEmitter<void>();
  @Output() save = new EventEmitter<void>();
  @Output() editAccount = new EventEmitter<PlanoContasResponse>();
  @Output() toggleStatus = new EventEmitter<PlanoContasResponse>();

  readonly tipoContaOptions = TIPO_CONTA_OPTIONS;
  readonly naturezaOptions = NATUREZA_OPTIONS;
  readonly classificacaoCustoOptions = CLASSIFICACAO_CUSTO_OPTIONS;
  readonly grupoDreOptions = GRUPO_DRE_OPTIONS;
  readonly grupoDreLabel = grupoDreLabel;
}
