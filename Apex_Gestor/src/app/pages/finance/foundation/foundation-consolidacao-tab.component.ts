import { CommonModule, CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonIcon,
  IonInput
} from '@ionic/angular/standalone';

import { ConsolidacaoCompetenciaResponse } from '../../../core/models';
import { ApexEmptyStateComponent } from '../../../shared/ui/empty-state/apex-empty-state.component';
import { grupoDreLabel } from './foundation.constants';

@Component({
  selector: 'app-foundation-consolidacao-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    CurrencyPipe,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardSubtitle,
    IonCardTitle,
    IonIcon,
    IonInput,
    ApexEmptyStateComponent
  ],
  templateUrl: './foundation-consolidacao-tab.component.html',
  styleUrl: './foundation-shared.css'
})
export class FoundationConsolidacaoTabComponent {
  @Input({ required: true }) canMutate = false;
  @Input({ required: true }) loading = false;
  @Input({ required: true }) saving = false;
  @Input({ required: true }) competencia = '';
  @Input({ required: true }) consolidacao: ConsolidacaoCompetenciaResponse | null = null;

  @Output() competenciaChange = new EventEmitter<string>();
  @Output() consultar = new EventEmitter<void>();
  @Output() recalcular = new EventEmitter<void>();
  @Output() verPendencias = new EventEmitter<void>();

  readonly grupoDreLabel = grupoDreLabel;
}
