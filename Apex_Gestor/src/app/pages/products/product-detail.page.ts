import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { Produto } from '../../core/models';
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
  PRODUCT_DISABLE_ROLES,
  PRODUCT_EDIT_ROLES,
  PRODUCT_LIST_DEFAULTS
} from './products.constants';

@Component({
  selector: 'app-product-detail',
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
      <main class="page product-detail-page">
        <apex-page-header
          kicker="Catálogo e Estoque"
          [title]="product()?.descricao || 'Detalhes do produto'"
          [subtitle]="product()?.marca || 'Consulta estruturada de classificação, saldo, preços e dados fiscais.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (product(); as item) {
            @if (canEdit()) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit(item)">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
            }
            @if (canDisable() && item.status !== 0) {
              <ion-button fill="outline" color="danger" type="button" [disabled]="mutating()" (click)="deactivate(item)">
                <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                Desativar
              </ion-button>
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
          <apex-error-summary title="Produto não disponível" [message]="errorMessage()" [traceId]="errorTraceId()" />
          <apex-empty-state icon="cube-outline" title="Não foi possível exibir este produto" description="Retorne à listagem para escolher outro registro.">
            <ion-button fill="outline" type="button" (click)="goBack()">Voltar para produtos</ion-button>
          </apex-empty-state>
        } @else {
          @if (product(); as item) {
            <section class="apex-detail-grid">
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Identificação e catálogo</h2>
                    <apex-status-badge [tone]="item.status === 0 ? 'neutral' : 'success'">
                      {{ item.status === 0 ? 'Inativo' : 'Ativo' }}
                    </apex-status-badge>
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>ID interno</dt><dd>#{{ item.idProduto }}</dd></div>
                    <div><dt>Código de barras</dt><dd class="apex-mono">{{ item.codigoBarras || '-' }}</dd></div>
                    <div><dt>Código interno</dt><dd class="apex-mono">{{ item.codigoInterno || '-' }}</dd></div>
                    <div><dt>Código original</dt><dd class="apex-mono">{{ item.codigoOriginal || '-' }}</dd></div>
                    <div><dt>Categoria</dt><dd>{{ item.categoria?.descricao || '-' }}</dd></div>
                    <div><dt>Fornecedor</dt><dd>{{ item.fornecedor?.razaoSocial || '-' }}</dd></div>
                    <div><dt>Grupo / Subgrupo</dt><dd>{{ item.grupo || '-' }}{{ item.subgrupo ? ' / ' + item.subgrupo : '' }}</dd></div>
                    <div><dt>Unidade / Embalagem</dt><dd>{{ item.unidadeMedida || 'UN' }}{{ item.embalagem ? ' · ' + item.embalagem : '' }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>

              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Preços, estoque e tributos</h2>
                    @if (item.quantidadeEstoque <= (item.estoqueMinimo ?? 0) && item.status !== 0) {
                      <apex-status-badge [tone]="item.quantidadeEstoque <= 0 ? 'danger' : 'warning'">
                        {{ item.quantidadeEstoque <= 0 ? 'Sem saldo' : 'Estoque baixo' }}
                      </apex-status-badge>
                    }
                  </div>
                  <dl class="apex-spec-grid">
                    <div><dt>Valor de venda</dt><dd class="apex-mono">{{ formatMoney(item.valorVenda) }}</dd></div>
                    <div><dt>Custo médio</dt><dd class="apex-mono">{{ formatMoney(item.custo) }}</dd></div>
                    <div><dt>Margem (%)</dt><dd>{{ item.margem ?? '-' }}</dd></div>
                    <div><dt>Saldo atual / mínimo</dt><dd class="apex-mono">{{ item.quantidadeEstoque }} / mín. {{ item.estoqueMinimo ?? 0 }}</dd></div>
                    <div><dt>Disponível vs Reservado</dt><dd class="apex-mono">{{ availableStock(item) }} disp. / {{ item.quantidadeReservada ?? 0 }} res.</dd></div>
                    <div><dt>Localização</dt><dd>{{ item.localizacao || '-' }}</dd></div>
                    <div><dt>Peso bruto / líquido</dt><dd class="apex-mono">{{ item.pesoBrutoKg ?? '-' }} kg / {{ item.pesoLiquidoKg ?? '-' }} kg</dd></div>
                    <div><dt>Volume / Dimensões</dt><dd class="apex-mono">{{ item.volumeM3 ?? '-' }} m³ ({{ item.alturaCm ?? '-' }}×{{ item.larguraCm ?? '-' }}×{{ item.comprimentoCm ?? '-' }} cm)</dd></div>
                    <div><dt>Regras logísticas</dt><dd>{{ logisticsFlagsSummary(item) }}</dd></div>
                    @if (item.cuidadosEspeciais) {
                      <div class="span-2"><dt>Cuidados especiais</dt><dd>{{ item.cuidadosEspeciais }}</dd></div>
                    }
                    <div><dt>Aquisição</dt><dd>{{ formatDate(item.dataAquisicao) }}</dd></div>
                    <div><dt>Situação fiscal</dt><dd>{{ item.situacaoFiscal || '-' }}</dd></div>
                    <div><dt>NCM / CFOP</dt><dd class="apex-mono">{{ item.ncm || '-' }} / {{ item.cfop || '-' }}</dd></div>
                    <div class="span-2"><dt>Alíquotas (ICMS / IPI / PIS / COFINS)</dt><dd>{{ item.icms ?? '-' }}% / {{ item.ipi ?? '-' }}% / {{ item.pis ?? '-' }}% / {{ item.cofins ?? '-' }}%</dd></div>
                    <div class="span-2"><dt>Observações</dt><dd>{{ item.observacoes || 'Sem observações registradas.' }}</dd></div>
                  </dl>
                </ion-card-content>
              </ion-card>
            </section>
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`.product-detail-page { display: grid; gap: 16px; }`]
})
export class ProductDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly product = signal<Produto | null>(null);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly canEdit = computed(() => this.session.hasAnyRole(PRODUCT_EDIT_ROLES));
  readonly canDisable = computed(() => this.session.hasAnyRole(PRODUCT_DISABLE_ROLES));
  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Produtos', link: '/products' },
    { label: this.product()?.descricao || 'Detalhes' }
  ]);

  constructor() {
    const id = Number(this.route.snapshot?.paramMap?.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de produto inválido.');
      return;
    }
    this.loading.set(true);
    this.api
      .getById<Produto>('/api/produtos', Math.trunc(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: (data) => this.product.set(data),
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o produto.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  formatMoney(value?: number): string {
    return currency(value);
  }

  formatDate(value?: string): string {
    return date(value);
  }

  availableStock(item: Produto): number {
    return Math.max(0, Number(item.quantidadeEstoque || 0) - Number(item.quantidadeReservada || 0));
  }

  logisticsFlagsSummary(item: Produto): string {
    const flags: string[] = [];
    if (item.fragil) flags.push('Frágil');
    if (item.exigeExpedicao) flags.push('Exige expedição');
    if (item.disponivelAreaVenda !== false) flags.push('Área de venda');
    if (item.controlaLote) flags.push('Lote');
    if (item.controlaSerie) flags.push('Série');
    if (item.exigeValidade) flags.push('Validade');
    return flags.length > 0 ? flags.join(' · ') : 'Padrão';
  }

  goBack(): void {
    const queryParams = readCrudReturnQueryParams('products', resolveAuthUserScope(this.auth), PRODUCT_LIST_DEFAULTS);
    void this.router.navigate(['/products'], { queryParams });
  }

  goToEdit(item: Produto): void {
    if (!item.idProduto || !this.canEdit()) return;
    void this.router.navigate(['/products', item.idProduto, 'edit']);
  }

  async deactivate(item: Produto): Promise<void> {
    if (!item.idProduto || !this.canDisable()) return;
    const confirmed = await this.dialog.confirm({
      title: 'Desativar produto?',
      message: `Desativar "${item.descricao}"?`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.mutating.set(true);
    this.api
      .patch<Produto>(`/api/produtos/${item.idProduto}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.product.set({ ...item, ...updated, status: 0 });
          this.toast.success('Produto desativado.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o produto.').message);
        }
      });
  }
}
