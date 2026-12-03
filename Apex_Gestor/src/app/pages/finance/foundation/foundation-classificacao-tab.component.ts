import { CommonModule, CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { FormGroup, FormsModule, ReactiveFormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonIcon,
  IonInput,
  IonSelect,
  IonSelectOption
} from '@ionic/angular/standalone';

import {
  Categoria,
  CentroCustoResponse,
  FormaPagamento,
  Fornecedor,
  ItemPendenteClassificacao,
  OrigemClassificacaoFinanceira,
  PendenciaClassificacaoResponse,
  PlanoContasResponse,
  RegraClassificacaoResponse,
  ResultadoClassificacaoLote,
  TipoDespesa
} from '../../../core/models';
import { ApexEmptyStateComponent } from '../../../shared/ui/empty-state/apex-empty-state.component';
import { ApexStatusBadgeComponent } from '../../../shared/ui/status-badge/apex-status-badge.component';
import {
  ORIGEM_CLASSIFICACAO_OPTIONS,
  PendingDraft,
  origemLabel
} from './foundation.constants';

@Component({
  selector: 'app-foundation-classificacao-tab',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    CurrencyPipe,
    FormsModule,
    ReactiveFormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardSubtitle,
    IonCardTitle,
    IonIcon,
    IonInput,
    IonSelect,
    IonSelectOption,
    ApexEmptyStateComponent,
    ApexStatusBadgeComponent
  ],
  templateUrl: './foundation-classificacao-tab.component.html',
  styleUrl: './foundation-shared.css'
})
export class FoundationClassificacaoTabComponent {
  @Input({ required: true }) canMutate = false;
  @Input({ required: true }) saving = false;
  @Input({ required: true }) pendencias: PendenciaClassificacaoResponse | null = null;
  @Input({ required: true }) selectedOrigem: '' | OrigemClassificacaoFinanceira = '';
  @Input({ required: true }) ultimoLoteResultado: ResultadoClassificacaoLote | null = null;
  @Input({ required: true }) visiblePendingItems: ItemPendenteClassificacao[] = [];
  @Input({ required: true }) launchableAccounts: PlanoContasResponse[] = [];
  @Input({ required: true }) activeCentrosCusto: CentroCustoResponse[] = [];
  @Input({ required: true }) regras: RegraClassificacaoResponse[] = [];
  @Input({ required: true }) editingRegraId: number | null = null;
  @Input({ required: true }) regraForm!: FormGroup;
  @Input({ required: true }) tiposDespesa: TipoDespesa[] = [];
  @Input({ required: true }) categorias: Categoria[] = [];
  @Input({ required: true }) formasPagamento: FormaPagamento[] = [];
  @Input({ required: true }) fornecedores: Fornecedor[] = [];
  @Input({ required: true }) pendingDrafts: Record<string, PendingDraft> = {};

  @Output() origemChange = new EventEmitter<'' | OrigemClassificacaoFinanceira>();
  @Output() aplicarAutomatico = new EventEmitter<void>();
  @Output() draftChange = new EventEmitter<{ item: ItemPendenteClassificacao; patch: Partial<PendingDraft> }>();
  @Output() reclassificar = new EventEmitter<ItemPendenteClassificacao>();
  @Output() editRegra = new EventEmitter<RegraClassificacaoResponse>();
  @Output() toggleRegraStatus = new EventEmitter<RegraClassificacaoResponse>();
  @Output() saveRegra = new EventEmitter<void>();
  @Output() resetRegraForm = new EventEmitter<void>();

  readonly origemOptions = ORIGEM_CLASSIFICACAO_OPTIONS;
  readonly origemLabel = origemLabel;

  pendingKey(item: ItemPendenteClassificacao): string {
    return `${item.origemTipo}:${item.registroId}`;
  }

  pendingDraft(item: ItemPendenteClassificacao): PendingDraft {
    return (
      this.pendingDrafts[this.pendingKey(item)] ?? {
        planoContaId: item.sugestaoPlanoContaId ?? null,
        centroCustoId: item.sugestaoCentroCustoId ?? null,
        motivo: ''
      }
    );
  }
}
