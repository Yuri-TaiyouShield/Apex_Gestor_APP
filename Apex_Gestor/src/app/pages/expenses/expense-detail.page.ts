import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { Despesa } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { currency, date } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  EXPENSE_CANCEL_ROLES,
  EXPENSE_LIST_DEFAULTS,
  EXPENSE_MANAGE_ROLES,
  EXPENSE_SETTLE_ROLES,
  expenseStateLabel,
  expenseStateTone,
  resolveExpenseState,
  todayLocalIsoDate
} from './expenses.constants';

@Component({
  selector: 'app-expense-detail',
  standalone: true,
  imports: [
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page expense-detail-page">
        <apex-page-header
          kicker="Financeiro e Contas a Pagar"
          [title]="expense()?.descricao || 'Detalhes da despesa'"
          [subtitle]="expense()?.tipoDespesa?.nome || expense()?.tipoDespesaNome || 'Consulta de valores, datas e classificação gerencial.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (expense(); as item) {
            @if (canModify(item)) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit(item)">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
            }
            @if (canSettle() && item.status !== 0 && !item.dataPagamento) {
              <ion-button fill="outline" color="success" type="button" [disabled]="mutating()" (click)="promptSettle(item)">
                <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                Marcar como paga
              </ion-button>
            }
            @if (canCancel() && item.status !== 0) {
              <ion-button fill="outline" color="danger" type="button" [disabled]="mutating()" (click)="confirmCancel(item)">
                <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                Cancelar despesa
              </ion-button>
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="18px" width="60%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <apex-error-summary title="Despesa não disponível" [message]="errorMessage()" [traceId]="errorTraceId()" />
          <apex-empty-state icon="receipt-outline" title="Não foi possível exibir esta despesa" description="Retorne à listagem para escolher outro lançamento.">
            <ion-button fill="outline" type="button" (click)="goBack()">Voltar para despesas</ion-button>
          </apex-empty-state>
        } @else {
          @if (expense(); as item) {
            <section class="apex-detail-grid">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Dados da despesa</h2>
                    <apex-status-badge [tone]="stateTone(item)">
                      {{ stateLabel(item) }}
                    </apex-status-badge>
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>ID interno</dt><dd>#{{ item.idDespesa }}</dd></div>
                    <div><dt>Valor</dt><dd class="apex-mono">{{ formatMoney(item.valor) }}</dd></div>
                    <div><dt>Data de vencimento</dt><dd>{{ formatDate(item.dataVencimento) }}</dd></div>
                    <div><dt>Data de pagamento</dt><dd>{{ formatDate(item.dataPagamento) }}</dd></div>
                    <div><dt>Data de competência</dt><dd>{{ formatDate(item.dataCompetencia) }}</dd></div>
                    <div><dt>Data de emissão</dt><dd>{{ formatDate(item.dataEmissao) }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Classificação contábil e gerencial</h2>
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>Tipo de despesa</dt><dd>{{ item.tipoDespesa?.nome || item.tipoDespesaNome || '-' }}</dd></div>
                    <div><dt>Conta gerencial</dt><dd>{{ item.planoContaCodigo ? item.planoContaCodigo + ' · ' : '' }}{{ item.planoContaNome || '-' }}</dd></div>
                    <div><dt>Centro de custo</dt><dd>{{ item.centroCustoCodigo ? item.centroCustoCodigo + ' · ' : '' }}{{ item.centroCustoNome || '-' }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>
            </section>
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`.expense-detail-page { display: grid; gap: 16px; }`]
})
export class ExpenseDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly expense = signal<Despesa | null>(null);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly canManage = computed(() => this.session.hasAnyRole(EXPENSE_MANAGE_ROLES));
  readonly canSettle = computed(() => this.session.hasAnyRole(EXPENSE_SETTLE_ROLES));
  readonly canCancel = computed(() => this.session.hasAnyRole(EXPENSE_CANCEL_ROLES));
  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Despesas', link: '/expenses' },
    { label: this.expense()?.descricao || 'Detalhes' }
  ]);

  constructor() {
    const id = Number(this.route.snapshot?.paramMap?.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de despesa inválido.');
      return;
    }
    this.loading.set(true);
    this.api
      .getById<Despesa>('/api/despesas', Math.trunc(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (data) => this.expense.set(data),
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar a despesa.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  canModify(item: Despesa): boolean {
    return this.canManage() && item.status !== 0 && !item.dataPagamento;
  }

  stateLabel(item: Despesa): string {
    return expenseStateLabel(resolveExpenseState(item));
  }

  stateTone(item: Despesa) {
    return expenseStateTone(resolveExpenseState(item));
  }

  formatMoney(value?: number): string {
    return currency(value);
  }

  formatDate(value?: string): string {
    return date(value);
  }

  goBack(): void {
    const queryParams = readCrudReturnQueryParams('expenses', resolveAuthUserScope(this.auth), EXPENSE_LIST_DEFAULTS);
    void this.router.navigate(['/expenses'], { queryParams });
  }

  goToEdit(item: Despesa): void {
    if (!item.idDespesa || !this.canModify(item)) return;
    void this.router.navigate(['/expenses', item.idDespesa, 'edit']);
  }

  async promptSettle(item: Despesa): Promise<void> {
    if (!item.idDespesa || !this.canSettle() || item.status === 0 || item.dataPagamento) return;
    const paymentDate = await this.dialog.prompt({
      title: 'Confirmar quitação de despesa',
      message: `Informe a data de pagamento para "${item.descricao}".`,
      label: 'Data do pagamento (AAAA-MM-DD)',
      initialValue: todayLocalIsoDate(),
      required: true,
      requiredMessage: 'Informe a data do pagamento.',
      confirmLabel: 'Confirmar pagamento',
      cancelLabel: 'Voltar'
    });
    if (!paymentDate) return;

    const trimmed = paymentDate.trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
      this.toast.danger('Data inválida. Use o formato AAAA-MM-DD.');
      return;
    }

    this.mutating.set(true);
    this.api
      .pagarDespesa(item.idDespesa, trimmed)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.expense.set({ ...item, ...updated });
          this.toast.success('Despesa marcada como paga.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível quitar a despesa.').message);
        }
      });
  }

  async confirmCancel(item: Despesa): Promise<void> {
    if (!item.idDespesa || !this.canCancel() || item.status === 0) return;
    const confirmed = await this.dialog.confirm({
      title: 'Cancelar despesa?',
      message: `Cancelar "${item.descricao}"?`,
      confirmLabel: 'Cancelar despesa',
      cancelLabel: 'Manter',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.mutating.set(true);
    this.api
      .patch<Despesa>(`/api/despesas/${item.idDespesa}/cancelar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.expense.set({ ...item, ...updated, status: 0 });
          this.toast.success('Despesa cancelada.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível cancelar a despesa.').message);
        }
      });
  }
}
