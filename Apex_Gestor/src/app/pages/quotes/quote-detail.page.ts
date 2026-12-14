import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { addIcons } from 'ionicons';
import { downloadOutline } from 'ionicons/icons';
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { QuotesApiService } from '../../core/api/quotes-api.service';
import { formatCpfCnpj, formatCurrencyBrl, formatDateBr, formatDateTimeBr, formatPhoneBr, formatQuantity } from '../../core/formatters';
import { OrcamentoComercial } from '../../core/models/commercial.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ApexPrintPreviewModalComponent } from '../../shared/ui/apex-print-preview-modal.component';
import { ApexEmptyStateComponent } from '../../shared/ui/empty-state/apex-empty-state.component';
import { ApexErrorSummaryComponent } from '../../shared/ui/error-summary/apex-error-summary.component';
import { ApexBreadcrumb, ApexPageHeaderComponent } from '../../shared/ui/page-header/apex-page-header.component';
import { ApexSkeletonComponent } from '../../shared/ui/skeleton/apex-skeleton.component';
import { ApexStatusBadgeComponent } from '../../shared/ui/status-badge/apex-status-badge.component';
import {
  QUOTE_APPROVE_ROLES,
  QUOTE_WRITE_ROLES,
  isQuoteCancelable,
  isQuoteConvertible,
  isQuoteEditable,
  quoteStatusLabel,
  quoteStatusTone
} from './quotes.constants';

@Component({
  selector: 'app-quote-detail',
  standalone: true,
  imports: [
    CommonModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexPrintPreviewModalComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page quote-detail-page">
        <apex-page-header
          kicker="Orçamento Comercial · Snapshot Congelado"
          [title]="quote()?.numeroOrcamento || 'Detalhes do Orçamento'"
          [subtitle]="quote() ? 'Cliente: ' + quote()!.clienteNome + ' · Validade: ' + formatDate(quote()!.validade) : 'Consulte itens congelados, descontos, impressão e conversão em venda.'"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar
          </ion-button>

          @if (quote(); as q) {
            <ion-button fill="outline" type="button" (click)="openPrintPreview(false)">
              <ion-icon slot="start" name="receipt-outline" aria-hidden="true"></ion-icon>
              Imprimir / Preview
            </ion-button>
            <ion-button fill="outline" type="button" (click)="downloadPdf(q.status === 'CONVERTIDO')">
              <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
              Baixar PDF
            </ion-button>
            @if (canWrite() && isEditable(q.status)) {
              <ion-button fill="outline" type="button" (click)="goToEdit(q.id)">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
            }
            @if (canApprove() && isEditable(q.status)) {
              <ion-button color="success" type="button" [disabled]="mutating()" (click)="approve()">
                <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                Aprovar
              </ion-button>
            }
            @if (canWrite() && isConvertible(q.status)) {
              <ion-button class="apex-btn-gradient" type="button" [disabled]="converting() || mutating()" (click)="convertToSale()">
                <ion-icon slot="start" name="cart-outline" aria-hidden="true"></ion-icon>
                {{ converting() ? 'Convertendo...' : 'Converter em Venda' }}
              </ion-button>
            }
            @if (q.vendaConvertidaId) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToCashier(q.vendaConvertidaId, q.id)">
                <ion-icon slot="start" name="cash-outline" aria-hidden="true"></ion-icon>
                Ir para Caixa (Venda #{{ q.vendaConvertidaId }})
              </ion-button>
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="40%" />
              <apex-skeleton height="18px" width="75%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <div class="error-retry-box">
            <apex-error-summary title="Não foi possível carregar o orçamento" [message]="errorMessage()" [traceId]="errorTraceId()" />
            <ion-button size="small" fill="outline" (click)="reload()">Tentar novamente</ion-button>
          </div>
          <apex-empty-state icon="document-text-outline" title="Orçamento indisponível" description="Volte para a listagem de orçamentos.">
            <ion-button fill="outline" (click)="goBack()">Voltar para orçamentos</ion-button>
          </apex-empty-state>
        } @else {
          @if (quote(); as q) {
          <div class="apex-banner is-info" role="status">
            <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
            <span>
              <strong>Snapshot congelado:</strong> descrições, unidades e valores unitários abaixo refletem o momento da gravação e não mudam com alterações posteriores do catálogo.
            </span>
          </div>

          <section class="apex-detail-grid">
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Dados comerciais e cliente</h2>
                  <apex-status-badge [tone]="statusTone(q.status)">{{ statusLabel(q.status) }}</apex-status-badge>
                </div>
                <dl class="apex-spec-grid">
                  <div><dt>Número</dt><dd class="apex-mono">{{ q.numeroOrcamento }}</dd></div>
                  <div><dt>Emitido em</dt><dd>{{ formatDateTime(q.criadoEm) }}</dd></div>
                  <div><dt>Cliente</dt><dd>{{ q.clienteNome }}</dd></div>
                  <div><dt>CPF/CNPJ</dt><dd>{{ formatDoc(q.clienteDocumento) }}</dd></div>
                  <div><dt>Telefone</dt><dd>{{ formatPhone(q.clienteTelefone) }}</dd></div>
                  <div><dt>Validade</dt><dd>{{ formatDate(q.validade) }}</dd></div>
                  <div><dt>Condição comercial</dt><dd>{{ q.condicaoPagamentoDescricao || 'A combinar' }}</dd></div>
                  <div><dt>Modalidade / Prazo</dt><dd>{{ q.modalidadeEntrega || 'RETIRADA_IMEDIATA' }}{{ q.prazoEntregaDias !== undefined && q.prazoEntregaDias !== null ? ' · ' + q.prazoEntregaDias + ' dia(s)' : '' }}</dd></div>
                  <div><dt>Vendedor</dt><dd>{{ q.vendedorNome || (q.vendedorUsuarioId ? '#' + q.vendedorUsuarioId : '-') }}</dd></div>
                  @if (q.observacoes) {
                    <div class="span-full"><dt>Observações</dt><dd>{{ q.observacoes }}</dd></div>
                  }
                </dl>
              </ion-card-content>
            </ion-card>

            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Totais e ciclo</h2>
                  @if (canWrite() && isCancelable(q.status)) {
                    <div class="secondary-actions">
                      <ion-button size="small" fill="outline" color="warning" [disabled]="mutating()" (click)="reject()">
                        Recusar
                      </ion-button>
                      <ion-button size="small" fill="outline" color="danger" [disabled]="mutating()" (click)="cancel()">
                        <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                        Cancelar
                      </ion-button>
                    </div>
                  }
                </div>
                <dl class="apex-spec-grid">
                  <div><dt>Valor bruto</dt><dd>{{ formatMoney(q.valorBruto) }}</dd></div>
                  <div><dt>Desconto aplicado</dt><dd>-{{ formatMoney(q.valorDesconto) }} ({{ q.descontoAplicadoPct ?? 0 }}%)</dd></div>
                  <div><dt>Frete</dt><dd>{{ formatMoney(q.valorFrete) }}</dd></div>
                  <div><dt>Total líquido</dt><dd><strong>{{ formatMoney(q.valorLiquido) }}</strong></dd></div>
                  @if (q.aprovadoEm) {
                    <div><dt>Aprovado em</dt><dd>{{ formatDateTime(q.aprovadoEm) }}</dd></div>
                  }
                  @if (q.convertidoEm) {
                    <div><dt>Convertido em</dt><dd>{{ formatDateTime(q.convertidoEm) }}</dd></div>
                  }
                  @if (q.vendaConvertidaId) {
                    <div><dt>Venda vinculada</dt><dd>#{{ q.vendaConvertidaId }}</dd></div>
                  }
                </dl>
                <div class="print-quick-row">
                  <ion-button size="small" fill="outline" (click)="openPrintPreview(true)">
                    Emitir 2ª Via (A4 / 80mm / 58mm)
                  </ion-button>
                </div>
              </ion-card-content>
            </ion-card>
          </section>

          <ion-card class="data-card">
            <ion-card-content class="apex-form-stack">
              <div class="apex-section-head">
                <h2>Itens congelados do orçamento ({{ q.itens.length }})</h2>
              </div>
              <div class="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Código</th>
                      <th>Descrição (snapshot)</th>
                      <th class="num">Qtd / Unidade</th>
                      <th class="num">Unitário</th>
                      <th class="num">Desconto</th>
                      <th class="num">Subtotal</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (item of q.itens; track $index) {
                      <tr>
                        <td>{{ item.ordem ?? ($index + 1) }}</td>
                        <td class="apex-mono">{{ item.codigoItem || (item.produtoId ? '#' + item.produtoId : '-') }}</td>
                        <td><strong>{{ item.descricaoItem }}</strong></td>
                        <td class="num">{{ formatItemQty(item.quantidade, item.unidadeMedida || 'UN') }}</td>
                        <td class="num">{{ formatMoney(item.valorUnitario) }}</td>
                        <td class="num">
                          {{ (item.valorDesconto ?? 0) > 0 ? '-' + formatMoney(item.valorDesconto!) : '-' }}
                        </td>
                        <td class="num"><strong>{{ formatMoney(item.valorTotal) }}</strong></td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            </ion-card-content>
          </ion-card>

          <apex-print-preview-modal />
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`
    .quote-detail-page { display: grid; gap: 14px; }
    .error-retry-box { display: grid; gap: 8px; justify-items: start; }
    .secondary-actions, .print-quick-row { display: flex; flex-wrap: wrap; gap: 8px; }
    .num { text-align: right; }
  `]
})
export class QuoteDetailPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly quotesApi = inject(QuotesApiService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);

  readonly quote = signal<OrcamentoComercial | null>(null);
  readonly loading = signal(true);
  readonly mutating = signal(false);
  readonly converting = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);
  readonly canWrite = computed(() => this.session.hasAnyRole(QUOTE_WRITE_ROLES));
  readonly canApprove = computed(() => this.session.hasAnyRole(QUOTE_APPROVE_ROLES));

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Orçamentos', link: '/quotes' },
    { label: this.quote()?.numeroOrcamento || 'Detalhes' }
  ]);

  private currentId = 0;

  constructor() {
    addIcons({ 'download-outline': downloadOutline });
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const parsed = Number(params.get('id') ?? 0);
      if (!Number.isFinite(parsed) || parsed <= 0) {
        this.loading.set(false);
        this.errorMessage.set('Identificador de orçamento inválido.');
        return;
      }
      this.currentId = parsed;
      this.reload();
    });
  }

  reload(): void {
    if (!this.currentId) {
      return;
    }
    this.loading.set(true);
    this.errorMessage.set('');
    this.errorTraceId.set(undefined);
    this.quotesApi
      .getById(this.currentId)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Orçamento não encontrado.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((q) => {
        if (q) {
          this.quote.set(q);
        }
      });
  }

  goBack(): void {
    void this.router.navigate(['/quotes']);
  }

  goToEdit(id: number): void {
    void this.router.navigate(['/quotes', id, 'edit']);
  }

  goToCashier(vendaId: number, orcamentoId: number): void {
    void this.router.navigate(['/cashier'], {
      queryParams: { vendaId, orcamentoId }
    });
  }

  openPrintPreview(segundaVia: boolean): void {
    const q = this.quote();
    if (!q) {
      return;
    }
    const doc = this.printService.fromQuote(q, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor',
      companyCnpj: this.session.activeFilialCnpj() || undefined,
      isSegundaVia: segundaVia
    });
    this.printService.openPreview(doc, 'A4');
  }

  downloadPdf(segundaVia: boolean): void {
    const q = this.quote();
    if (!q) {
      return;
    }
    const doc = this.printService.fromQuote(q, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor',
      companyCnpj: this.session.activeFilialCnpj() || undefined,
      isSegundaVia: segundaVia
    });
    this.printService
      .downloadPdf(doc)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao baixar PDF do orçamento.');
          this.toast.danger(parsed.message);
          return of(null);
        }),
        finalize(() => this.printService.downloadingPdf.set(false))
      )
      .subscribe((blob) => {
        if (blob) {
          this.toast.success('Download do PDF iniciado.');
        }
      });
  }

  async approve(): Promise<void> {
    const q = this.quote();
    if (!q || this.mutating()) {
      return;
    }
    this.mutating.set(true);
    this.quotesApi
      .approve(q.id)
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível aprovar o orçamento.').message);
          return of(null);
        }),
        finalize(() => this.mutating.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.quote.set(updated);
        this.toast.success(`Orçamento ${updated.numeroOrcamento} aprovado.`);
      });
  }

  async reject(): Promise<void> {
    const q = this.quote();
    if (!q || this.mutating()) {
      return;
    }
    const motivo = await this.dialog.prompt({
      title: `Recusar orçamento ${q.numeroOrcamento}?`,
      label: 'Motivo da recusa (opcional)',
      placeholder: 'Ex.: cliente optou por outro prazo...',
      required: false,
      confirmLabel: 'Recusar orçamento',
      cancelLabel: 'Voltar',
      tone: 'warning'
    });
    if (motivo === null) {
      return;
    }
    this.mutating.set(true);
    this.quotesApi
      .reject(q.id, motivo)
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível recusar o orçamento.').message);
          return of(null);
        }),
        finalize(() => this.mutating.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.quote.set(updated);
        this.toast.success(`Orçamento ${updated.numeroOrcamento} marcado como recusado.`);
      });
  }

  async cancel(): Promise<void> {
    const q = this.quote();
    if (!q || this.mutating()) {
      return;
    }
    const ok = await this.dialog.confirm({
      title: `Cancelar orçamento ${q.numeroOrcamento}?`,
      message: 'Orçamentos cancelados não podem mais ser convertidos em venda.',
      confirmLabel: 'Cancelar orçamento',
      cancelLabel: 'Manter',
      tone: 'danger'
    });
    if (!ok) {
      return;
    }
    this.mutating.set(true);
    this.quotesApi
      .cancel(q.id)
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível cancelar o orçamento.').message);
          return of(null);
        }),
        finalize(() => this.mutating.set(false))
      )
      .subscribe((updated) => {
        if (!updated) {
          return;
        }
        this.quote.set(updated);
        this.toast.success(`Orçamento ${updated.numeroOrcamento} cancelado.`);
      });
  }

  async convertToSale(): Promise<void> {
    const q = this.quote();
    if (!q || this.converting() || this.mutating()) {
      return;
    }
    const ok = await this.dialog.confirm({
      title: `Converter ${q.numeroOrcamento} em Venda?`,
      message: `Será criada uma venda real no valor de ${this.formatMoney(q.valorLiquido)} com os preços congelados do orçamento.`,
      confirmLabel: 'Converter em Venda',
      cancelLabel: 'Revisar',
      tone: 'primary'
    });
    if (!ok) {
      return;
    }
    this.converting.set(true);
    const convertBody = {
      ...(q.modalidadeEntrega ? { modalidadeEntrega: q.modalidadeEntrega } : {}),
      ...(q.prazoEntregaDias !== undefined && q.prazoEntregaDias !== null
        ? { prazoEntregaDias: q.prazoEntregaDias }
        : {})
    };
    const convert$ = Object.keys(convertBody).length > 0
      ? this.quotesApi.convertToSale(q.id, convertBody)
      : this.quotesApi.convertToSale(q.id);
    convert$
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível converter o orçamento em venda.').message);
          return of(null);
        }),
        finalize(() => this.converting.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        this.toast.success(
          res.jaConvertidoIdempotente
            ? `Orçamento já convertido na venda #${res.vendaConvertidaId}.`
            : `Venda #${res.vendaConvertidaId} criada com sucesso!`
        );
        this.goToCashier(res.vendaConvertidaId, res.orcamentoId);
      });
  }

  statusLabel = quoteStatusLabel;
  statusTone = quoteStatusTone;
  isEditable = isQuoteEditable;
  isConvertible = isQuoteConvertible;
  isCancelable = isQuoteCancelable;
  formatMoney = (v: number) => formatCurrencyBrl(v);
  formatDate = (v: string) => formatDateBr(v);
  formatDateTime = (v?: string | null) => formatDateTimeBr(v);
  formatDoc = (v?: string | null) => formatCpfCnpj(v);
  formatPhone = (v?: string | null) => formatPhoneBr(v);
  formatItemQty = (q: number, u: string) =>
    formatQuantity(q, { minDecimals: Number.isInteger(q) ? 0 : 3, maxDecimals: 3, unit: u });
}
