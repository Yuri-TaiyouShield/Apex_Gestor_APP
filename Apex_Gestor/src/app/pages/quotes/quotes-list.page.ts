import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon, IonSearchbar, IonSelect, IonSelectOption } from '@ionic/angular/standalone';
import { addIcons } from 'ionicons';
import { downloadOutline } from 'ionicons/icons';
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { QuotesApiService } from '../../core/api/quotes-api.service';
import { formatCurrencyBrl, formatDateBr } from '../../core/formatters';
import { OrcamentoComercial, StatusOrcamentoComercial } from '../../core/models/commercial.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ApexPrintPreviewModalComponent } from '../../shared/ui/apex-print-preview-modal.component';
import { ApexEmptyStateComponent } from '../../shared/ui/empty-state/apex-empty-state.component';
import { ApexErrorSummaryComponent } from '../../shared/ui/error-summary/apex-error-summary.component';
import { ApexBreadcrumb, ApexPageHeaderComponent } from '../../shared/ui/page-header/apex-page-header.component';
import { ApexPaginationComponent } from '../../shared/ui/pagination/apex-pagination.component';
import { ApexSkeletonComponent } from '../../shared/ui/skeleton/apex-skeleton.component';
import { ApexStatusBadgeComponent } from '../../shared/ui/status-badge/apex-status-badge.component';
import {
  QUOTE_STATUS_OPTIONS,
  QUOTE_WRITE_ROLES,
  isQuoteConvertible,
  isQuoteEditable,
  quoteStatusLabel,
  quoteStatusTone
} from './quotes.constants';

@Component({
  selector: 'app-quotes-list',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    IonSearchbar,
    IonSelect,
    IonSelectOption,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexPaginationComponent,
    ApexPrintPreviewModalComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page quotes-list-page">
        <apex-page-header
          kicker="Comercial · Sem Baixa de Estoque"
          title="Orçamentos Comerciais"
          subtitle="Orçamentos salvos com validade, snapshot de preços congelado, impressão A4/80mm/58mm e conversão idempotente em venda."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="load()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
          @if (canWrite()) {
            <ion-button class="apex-btn-gradient" type="button" (click)="goToNew()">
              <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
              Novo orçamento
            </ion-button>
          }
        </apex-page-header>

        <div class="apex-banner is-info" role="status">
          <ion-icon name="document-text-outline" aria-hidden="true"></ion-icon>
          <span>
            <strong>Rascunho Local</strong> fica apenas no PDV em andamento ·
            <strong>Orçamento Salvo</strong> fica numerado no servidor sem baixar estoque/caixa/fiscal ·
            <strong>Venda</strong> só nasce ao clicar em <em>Converter em Venda</em> ou enviar pelo PDV.
          </span>
        </div>

        <ion-card class="toolbar-card filter-card">
          <ion-card-content class="filter-grid">
            <ion-searchbar
              placeholder="Buscar por nº orçamento, cliente ou documento..."
              [(ngModel)]="query"
              (keyup.enter)="applyFilters()"
            ></ion-searchbar>
            <ion-select label="Status" label-placement="stacked" [(ngModel)]="statusFilter" (ngModelChange)="applyFilters()">
              @for (opt of statusOptions; track opt.value) {
                <ion-select-option [value]="opt.value">{{ opt.label }}</ion-select-option>
              }
            </ion-select>
            <label class="date-filter">
              <span>De</span>
              <input type="date" class="apex-field-control" [(ngModel)]="dataInicio" (change)="applyFilters()" />
            </label>
            <label class="date-filter">
              <span>Até</span>
              <input type="date" class="apex-field-control" [(ngModel)]="dataFim" (change)="applyFilters()" />
            </label>
            <ion-button type="button" (click)="applyFilters()" [disabled]="loading()">Filtrar</ion-button>
          </ion-card-content>
        </ion-card>

        @if (errorMessage()) {
          <div class="error-retry-box">
            <apex-error-summary title="Falha ao carregar orçamentos" [message]="errorMessage()" [traceId]="errorTraceId()" />
            <ion-button size="small" fill="outline" (click)="load()">Tentar novamente</ion-button>
          </div>
        }

        <ion-card class="data-card">
          <ion-card-content>
            @if (loading()) {
              <div class="apex-skeleton-card" aria-busy="true">
                <apex-skeleton height="24px" width="40%" />
                <apex-skeleton height="48px" width="100%" />
                <apex-skeleton height="48px" width="100%" />
              </div>
            } @else if (quotes().length === 0) {
              <apex-empty-state
                icon="document-text-outline"
                title="Nenhum orçamento encontrado"
                description="Ajuste os filtros ou crie um novo orçamento comercial sem impacto no estoque."
              >
                @if (canWrite()) {
                  <ion-button class="apex-btn-gradient" (click)="goToNew()">Criar orçamento</ion-button>
                }
              </apex-empty-state>
            } @else {
              <div class="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Número</th>
                      <th>Cliente</th>
                      <th>Validade</th>
                      <th>Itens</th>
                      <th class="num">Total Líquido</th>
                      <th>Status</th>
                      <th>Ações</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (quote of quotes(); track quote.id) {
                      <tr>
                        <td>
                          <strong>{{ quote.numeroOrcamento }}</strong>
                          <small>#{{ quote.id }}</small>
                        </td>
                        <td>
                          <strong>{{ quote.clienteNome }}</strong>
                          @if (quote.clienteDocumento) {
                            <small>{{ quote.clienteDocumento }}</small>
                          }
                        </td>
                        <td>{{ formatDate(quote.validade) }}</td>
                        <td>{{ quote.itens.length || 0 }}</td>
                        <td class="num"><strong>{{ formatMoney(quote.valorLiquido) }}</strong></td>
                        <td>
                          <apex-status-badge [tone]="statusTone(quote.status)">
                            {{ statusLabel(quote.status) }}
                          </apex-status-badge>
                          @if (quote.vendaConvertidaId) {
                            <small>Venda #{{ quote.vendaConvertidaId }}</small>
                          }
                        </td>
                        <td>
                          <div class="table-actions">
                            <ion-button size="small" fill="outline" (click)="openDetail(quote.id)">
                              <ion-icon slot="icon-only" name="eye-outline" aria-label="Detalhes"></ion-icon>
                            </ion-button>
                            @if (canWrite() && isEditable(quote.status)) {
                              <ion-button size="small" fill="outline" (click)="openEdit(quote.id)">
                                <ion-icon slot="icon-only" name="create-outline" aria-label="Editar"></ion-icon>
                              </ion-button>
                            }
                            <ion-button size="small" fill="outline" (click)="previewQuote(quote)" title="Visualizar / Imprimir">
                              <ion-icon slot="icon-only" name="receipt-outline" aria-label="Imprimir"></ion-icon>
                            </ion-button>
                            <ion-button size="small" fill="outline" (click)="downloadQuotePdf(quote)" title="Baixar PDF">
                              <ion-icon slot="icon-only" name="download-outline" aria-label="PDF"></ion-icon>
                            </ion-button>
                            @if (canWrite() && isConvertible(quote.status)) {
                              <ion-button
                                size="small"
                                class="apex-btn-gradient"
                                [disabled]="convertingId() === quote.id"
                                (click)="convertToSale(quote)"
                              >
                                {{ convertingId() === quote.id ? 'Convertendo...' : 'Converter em Venda' }}
                              </ion-button>
                            }
                          </div>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>

              <apex-pagination
                [page]="page() + 1"
                [pageSize]="pageSize()"
                [totalItems]="totalElements()"
                itemLabel="orçamentos"
                (pageChange)="onPageChange($event)"
                (pageSizeChange)="onPageSizeChange($event)"
              />
            }
          </ion-card-content>
        </ion-card>

        <apex-print-preview-modal />
      </main>
    </ion-content>
  `,
  styles: [`
    .quotes-list-page { display: grid; gap: 14px; }
    .filter-grid { align-items: end; display: grid; gap: 10px; grid-template-columns: minmax(220px, 1.6fr) minmax(170px, 1fr) 150px 150px auto; }
    .date-filter { display: grid; gap: 4px; font-size: var(--apex-font-size-xs); color: var(--apex-text-muted); font-weight: 600; }
    .error-retry-box { display: grid; gap: 8px; justify-items: start; }
    .num { text-align: right; }
    td small { color: var(--apex-text-muted); display: block; font-size: 0.74rem; }
    @media (max-width: 1020px) { .filter-grid { grid-template-columns: 1fr; } }
  `]
})
export class QuotesListPage {
  private readonly quotesApi = inject(QuotesApiService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Orçamentos' }
  ];
  readonly statusOptions = QUOTE_STATUS_OPTIONS;
  readonly quotes = signal<OrcamentoComercial[]>([]);
  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);
  readonly page = signal(0);
  readonly pageSize = signal(20);
  readonly totalElements = signal(0);
  readonly convertingId = signal<number | null>(null);
  readonly canWrite = computed(() => this.session.hasAnyRole(QUOTE_WRITE_ROLES));

  query = '';
  statusFilter: StatusOrcamentoComercial | '' = '';
  dataInicio = '';
  dataFim = '';

  constructor() {
    addIcons({ 'download-outline': downloadOutline });
    this.load();
  }

  ionViewWillEnter(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.errorTraceId.set(undefined);

    this.quotesApi
      .list({
        q: this.query.trim() || undefined,
        status: this.statusFilter || undefined,
        dataInicio: this.dataInicio || undefined,
        dataFim: this.dataFim || undefined,
        page: this.page(),
        size: this.pageSize()
      })
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os orçamentos.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        if (!res) {
          return;
        }
        this.quotes.set(res.content);
        this.totalElements.set(res.totalElements);
      });
  }

  applyFilters(): void {
    this.page.set(0);
    this.load();
  }

  onPageChange(oneBasedPage: number): void {
    this.page.set(Math.max(0, oneBasedPage - 1));
    this.load();
  }

  onPageSizeChange(size: number): void {
    this.pageSize.set(size);
    this.page.set(0);
    this.load();
  }

  goToNew(): void {
    void this.router.navigate(['/quotes/new']);
  }

  openDetail(id: number): void {
    void this.router.navigate(['/quotes', id]);
  }

  openEdit(id: number): void {
    void this.router.navigate(['/quotes', id, 'edit']);
  }

  previewQuote(quote: OrcamentoComercial): void {
    const doc = this.printService.fromQuote(quote, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor',
      companyCnpj: this.session.activeFilialCnpj() || undefined
    });
    this.printService.openPreview(doc, 'A4');
  }

  downloadQuotePdf(quote: OrcamentoComercial): void {
    const doc = this.printService.fromQuote(quote, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor',
      companyCnpj: this.session.activeFilialCnpj() || undefined,
      isSegundaVia: quote.status === 'CONVERTIDO'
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
          this.toast.success(`PDF do orçamento ${quote.numeroOrcamento} baixado.`);
        }
      });
  }

  async convertToSale(quote: OrcamentoComercial): Promise<void> {
    if (this.convertingId() !== null) {
      return;
    }
    const ok = await this.dialog.confirm({
      title: `Converter ${quote.numeroOrcamento} em Venda?`,
      message: `Os itens e preços congelados (${this.formatMoney(quote.valorLiquido)}) serão enviados para recebimento no Caixa.`,
      confirmLabel: 'Converter em Venda',
      cancelLabel: 'Cancelar',
      tone: 'primary'
    });
    if (!ok) {
      return;
    }

    this.convertingId.set(quote.id);
    this.quotesApi
      .convertToSale(quote.id)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível converter o orçamento em venda.');
          this.toast.danger(parsed.message);
          return of(null);
        }),
        finalize(() => this.convertingId.set(null))
      )
      .subscribe((result) => {
        if (!result) {
          return;
        }
        this.toast.success(
          result.jaConvertidoIdempotente
            ? `Orçamento já convertido na venda #${result.vendaConvertidaId}. Abrindo Caixa.`
            : `Venda #${result.vendaConvertidaId} criada! Redirecionando para o Caixa.`
        );
        void this.router.navigate(['/cashier'], {
          queryParams: {
            vendaId: result.vendaConvertidaId,
            orcamentoId: result.orcamentoId
          }
        });
      });
  }

  statusLabel = quoteStatusLabel;
  statusTone = quoteStatusTone;
  isEditable = isQuoteEditable;
  isConvertible = isQuoteConvertible;
  formatMoney = (v: number) => formatCurrencyBrl(v);
  formatDate = (v: string) => formatDateBr(v);
}
