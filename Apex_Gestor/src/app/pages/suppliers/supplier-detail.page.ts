import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { formatDocumentDisplay } from '../../core/form-validators';
import { Fornecedor } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { date } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import { SUPPLIER_LIST_DEFAULTS, SUPPLIER_WRITE_ROLES } from './suppliers.constants';

@Component({
  selector: 'app-supplier-detail',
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
      <main class="page supplier-detail-page">
        <apex-page-header
          kicker="Compras e Suprimentos"
          [title]="supplier()?.razaoSocial || 'Detalhes do fornecedor'"
          [subtitle]="supplier()?.nomeFantasia || 'Consulta estruturada de dados fiscais, contatos e endereço.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (supplier(); as item) {
            @if (canWrite()) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit(item)">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
              @if (item.status !== 0) {
                <ion-button fill="outline" color="danger" type="button" [disabled]="mutating()" (click)="deactivate(item)">
                  <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                  Desativar
                </ion-button>
              }
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="18px" width="70%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <apex-error-summary title="Fornecedor não disponível" [message]="errorMessage()" [traceId]="errorTraceId()" />
          <apex-empty-state icon="business-outline" title="Não foi possível exibir este fornecedor" description="Retorne à listagem para escolher outro registro.">
            <ion-button fill="outline" type="button" (click)="goBack()">Voltar para fornecedores</ion-button>
          </apex-empty-state>
        } @else {
          @if (supplier(); as item) {
            <section class="apex-detail-grid">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Identificação e fiscal</h2>
                    <apex-status-badge [tone]="item.status === 0 ? 'neutral' : 'success'">
                      {{ item.status === 0 ? 'Inativo' : 'Ativo' }}
                    </apex-status-badge>
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>ID interno</dt><dd>#{{ item.idFornecedor }}</dd></div>
                    <div><dt>CNPJ</dt><dd class="apex-mono">{{ formatDoc(item.cnpj) }}</dd></div>
                    <div><dt>Inscrição Estadual</dt><dd>{{ item.inscricaoEstadual || '-' }}</dd></div>
                    <div><dt>Situação fiscal</dt><dd>{{ item.situacaoFiscal || '-' }}</dd></div>
                    <div><dt>Cadastro em</dt><dd>{{ formatDate(item.dataCadastro) }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Contatos e comercial</h2>
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>Telefone</dt><dd>{{ item.telefone || '-' }}</dd></div>
                    <div><dt>Celular</dt><dd>{{ item.celular || '-' }}</dd></div>
                    <div class="span-full"><dt>E-mail</dt><dd>{{ item.email || '-' }}</dd></div>
                    <div><dt>Condições de pagamento</dt><dd>{{ item.condicoesPagamento || '-' }}</dd></div>
                    <div><dt>Dados bancários</dt><dd>{{ item.dadosBancarios || '-' }}</dd></div>
                    <div class="span-full"><dt>Observações</dt><dd>{{ item.observacoes || 'Nenhuma observação.' }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>
            </section>

            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head"><h2>Endereço</h2></div>
                @if (item.endereco; as end) {
                  <dl class="apex-spec-grid">
                    <div class="span-full">
                      <dt>Logradouro</dt>
                      <dd>{{ end.logradouro || '-' }} @if (end.numero) { , {{ end.numero }} } @if (end.complemento) { — {{ end.complemento }} }</dd>
                    </div>
                    <div><dt>Bairro</dt><dd>{{ end.bairro || '-' }}</dd></div>
                    <div><dt>Cidade / UF</dt><dd>{{ end.cidade || '-' }} @if (end.uf || end.estado) { / {{ end.uf || end.estado }} }</dd></div>
                    <div><dt>CEP</dt><dd>{{ end.cep || '-' }}</dd></div>
                  </dl>
                } @else {
                  <p class="apex-field-hint">Nenhum endereço vinculado.</p>
                }
              </ion-card-content>
            </ion-card>
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`.supplier-detail-page { display: grid; gap: 16px; }`]
})
export class SupplierDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly supplier = signal<Fornecedor | null>(null);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly canWrite = computed(() => this.session.hasAnyRole(SUPPLIER_WRITE_ROLES));
  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Fornecedores', link: '/suppliers' },
    { label: this.supplier()?.razaoSocial || 'Detalhes' }
  ]);

  constructor() {
    const id = Number(this.route.snapshot?.paramMap?.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de fornecedor inválido.');
      return;
    }
    this.loading.set(true);
    this.api
      .getById<Fornecedor>('/api/fornecedores', Math.trunc(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (data) => this.supplier.set(data),
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o fornecedor.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  formatDoc(value?: string): string {
    return formatDocumentDisplay(value);
  }

  formatDate(value?: string): string {
    return date(value);
  }

  goBack(): void {
    const queryParams = readCrudReturnQueryParams('suppliers', resolveAuthUserScope(this.auth), SUPPLIER_LIST_DEFAULTS);
    void this.router.navigate(['/suppliers'], { queryParams });
  }

  goToEdit(item: Fornecedor): void {
    if (!item.idFornecedor || !this.canWrite()) return;
    void this.router.navigate(['/suppliers', item.idFornecedor, 'edit']);
  }

  async deactivate(item: Fornecedor): Promise<void> {
    if (!item.idFornecedor || !this.canWrite()) return;
    const confirmed = await this.dialog.confirm({
      title: 'Desativar fornecedor?',
      message: `Desativar "${item.razaoSocial}"?`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.mutating.set(true);
    this.api
      .patch<Fornecedor>(`/api/fornecedores/${item.idFornecedor}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.supplier.set({ ...item, ...updated, status: 0 });
          this.toast.success('Fornecedor desativado.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o fornecedor.').message);
        }
      });
  }
}
