import { CommonModule } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonContent,
  IonIcon,
  IonItem,
  IonSearchbar,
  IonSelect,
  IonSelectOption,
  IonTextarea
} from '@ionic/angular/standalone';
import { addIcons } from 'ionicons';
import { downloadOutline } from 'ionicons/icons';
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AgendamentoEntrega, ModalidadeEntrega, Venda, VendaDevolucaoRequest, VendaStatus } from '../core/models';
import { CommercialDocumentPrintService } from '../core/printing/commercial-document-print.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency, date } from '../core/view-utils';
import { ApexPrintPreviewModalComponent } from '../shared/ui/apex-print-preview-modal.component';
import { agendamentoStatusLabel } from './logistics/logistics.constants';

@Component({
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonContent,
    IonSearchbar,
    IonSelect,
    IonSelectOption,
    IonButton,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardTitle,
    IonCardSubtitle,
    IonIcon,
    IonItem,
    IonTextarea,
    ApexPrintPreviewModalComponent
  ],
  template: `
    <ion-content><main class="page history-page">
      <header class="page-header"><div><span class="page-kicker">Pós-venda auditável</span><h1>Histórico de Vendas</h1>
        <p>Localize por ID, número, cliente, vendedor, produto, código interno ou código de barras.</p></div></header>
      <section class="filter-bar"><ion-searchbar [(ngModel)]="query" placeholder="ID, cliente, produto ou código de barras" (keyup.enter)="load()"></ion-searchbar>
        <ion-select [(ngModel)]="status" placeholder="Todos os status"> <ion-select-option value="">Todos</ion-select-option>@for (item of statuses; track item) { <ion-select-option [value]="item">{{ item }}</ion-select-option> }</ion-select>
        <ion-button (click)="load()" [disabled]="loading()">Buscar</ion-button></section>
      @if (message()) {
        <div class="state-line" [class.warning]="error()">
          <span>{{ message() }}</span>
          @if (error()) {
            <ion-button size="small" fill="outline" (click)="load()">Tentar novamente</ion-button>
          }
        </div>
      }
      <ion-card class="data-card"><ion-card-content><div class="table-wrap"><table><thead><tr><th>ID</th><th>Status</th><th>Logística</th><th>Cliente / vendedor</th><th>Itens</th><th>Total</th><th>Data</th><th>Ações</th></tr></thead><tbody>
        @for (sale of sales(); track sale.idVenda) { <tr><td><strong>#{{ sale.idVenda }}</strong><small>{{ sale.numeroVenda }}</small></td><td><span class="status-pill" [class.active]="sale.status === 'FINALIZADA' || sale.status === 'PAGA'">{{ sale.status }}</span>@if (sale.motivoRecusa) { <small>Motivo: {{ sale.motivoRecusa }}</small> }</td><td><span class="status-pill">{{ deliveryBadgeLabel(sale.tipoEntrega) }}</span>@if ((sale.valorFrete ?? 0) > 0) { <small>Frete {{ money(sale.valorFrete!) }}</small> }</td><td>{{ sale.clienteNome }}<small>{{ sale.usuarioNome }}</small></td><td>{{ sale.itens.length }}<small>@for (item of sale.itens; track item.produtoId) { {{ item.quantidade }}× {{ item.descricao }} · }</small></td><td>{{ money(sale.valorTotal) }}@if ((sale.valorSaldoPendente ?? 0) > 0) { <small>Saldo: {{ money(sale.valorSaldoPendente!) }}</small> }</td><td>{{ asDate(sale.dataVenda) }}</td><td><ion-button size="small" fill="outline" (click)="select(sale)">Detalhes</ion-button></td></tr> }
        @empty { <tr><td colspan="8"><div class="empty-state">Nenhuma venda encontrada para os filtros.</div></td></tr> }
      </tbody></table></div></ion-card-content></ion-card>

      @if (selected(); as sale) {
        <ion-card class="data-card detail-card">
          <ion-card-header>
            <ion-card-title>{{ sale.numeroVenda || '#' + sale.idVenda }}</ion-card-title>
            <ion-card-subtitle>
              {{ sale.status }} · empresa {{ sale.empresaId }} / filial {{ sale.filialId }}
              @if (sale.filialCnpj) { · CNPJ {{ sale.filialCnpj }} }
            </ion-card-subtitle>
          </ion-card-header>
          <ion-card-content class="stack">
            <div class="detail-grid">
              <span><small>Valor bruto</small><strong>{{ money(sale.valorBruto ?? (sale.valorTotal + sale.desconto)) }}</strong></span>
              <span>
                <small>Desconto ({{ sale.descontoTipo || 'VALOR' }})</small>
                <strong>{{ money(sale.desconto) }} @if (sale.descontoPercentual) { ({{ sale.descontoPercentual | number:'1.1-2' }}%) }</strong>
              </span>
              <span><small>Total líquido</small><strong>{{ money(sale.valorTotal) }}</strong></span>
              <span><small>Pago / Pendente</small><strong>{{ money(sale.valorPagoParcial ?? sale.valorTotal) }} / {{ money(sale.valorSaldoPendente ?? 0) }}</strong></span>
            </div>
            @if (sale.motivoDesconto) {
              <p class="muted-note">Motivo do desconto: {{ sale.motivoDesconto }}</p>
            }

            <div class="print-row">
              <ion-button size="small" class="apex-btn-gradient" (click)="openSalePrintPreview(sale)">
                <ion-icon slot="start" name="eye-outline" aria-hidden="true"></ion-icon>
                Visualizar / Imprimir 2ª Via (A4 / 80mm / 58mm)
              </ion-button>
              <ion-button size="small" fill="outline" (click)="downloadSalePdf(sale)">
                <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                Baixar Comprovante PDF
              </ion-button>
              <ion-button size="small" fill="outline" (click)="reprintSaleReceipt(sale)">
                <ion-icon slot="start" name="receipt-outline" aria-hidden="true"></ion-icon>
                Reimprimir Recibo ESC/POS
              </ion-button>
            </div>
            @if (receiptPreview()) {
              <pre class="receipt-preview" aria-label="Pré-visualização do recibo ESC/POS">{{ receiptPreview() }}</pre>
            }

            <section class="subblock">
              <strong>Componentes de pagamento ({{ sale.pagamentos.length }})</strong>
              @if (sale.pagamentos.length > 0) {
                <div class="payments-list">
                  @for (pag of sale.pagamentos; track $index) {
                    <div class="payment-row">
                      <span>
                        <strong>{{ pag.nome }}</strong>
                        <small>
                          {{ pag.numeroParcelas }}x · {{ pag.statusPagamento || 'PROCESSADO' }}
                          @if (pag.bandeira) { · {{ pag.bandeira }} }
                          @if (pag.dataVencimento) { · Venc.: {{ pag.dataVencimento }} }
                        </small>
                      </span>
                      <strong>
                        {{ money(pag.valorPago) }}
                        @if (pag.valorTaxa) { <small>Taxa: {{ money(pag.valorTaxa) }}</small> }
                      </strong>
                    </div>
                  }
                </div>
              } @else {
                <p class="muted-note">Nenhum pagamento registrado para esta venda ainda.</p>
              }
            </section>

            <section class="subblock">
              <div class="logistics-detail-head">
                <strong>Entregas e Agendamentos ({{ saleSchedules().length }})</strong>
                <ion-button size="small" fill="outline" (click)="goToScheduleOrder(sale.idVenda)">
                  Agendar / Dividir Entrega
                </ion-button>
              </div>
              @if (saleSchedules().length > 0) {
                <div class="payments-list">
                  @for (ag of saleSchedules(); track ag.id) {
                    <div class="payment-row">
                      <span>
                        <strong>{{ ag.codigoAgendamento || ('#' + ag.id) }} · {{ deliveryBadgeLabel(ag.modalidade) }}</strong>
                        <small>{{ ag.dataAgendada ? asDate(ag.dataAgendada) : '-' }} {{ ag.janelaNome ? '· ' + ag.janelaNome : '' }} · {{ scheduleStatusLabel(ag.status) }}</small>
                      </span>
                      <strong>{{ ag.itens.length }} item(ns)</strong>
                    </div>
                  }
                </div>
              } @else {
                <p class="muted-note">Modalidade da venda: {{ deliveryBadgeLabel(sale.tipoEntrega) }}. Nenhum agendamento logístico vinculado ainda.</p>
              }
            </section>

            <section class="subblock">
              <strong>Observações individuais da venda</strong>
              <small class="muted-note">Alterar estas observações atualiza apenas esta venda, sem afetar o cadastro do cliente ou outras compras.</small>
              <ion-item>
                <ion-textarea label="A. Observações gerais da venda" label-placement="stacked" rows="2" [(ngModel)]="editObservacao"></ion-textarea>
              </ion-item>
              <ion-item>
                <ion-textarea label="B. Informações sobre entrega" label-placement="stacked" rows="2" [(ngModel)]="editObservacaoEntrega"></ion-textarea>
              </ion-item>
              <ion-item>
                <ion-textarea label="C. Informações financeiras / comerciais" label-placement="stacked" rows="2" [(ngModel)]="editObservacaoFinanceira"></ion-textarea>
              </ion-item>
              <div>
                <ion-button size="small" fill="outline" [disabled]="savingNotes()" (click)="saveObservations(sale)">
                  {{ savingNotes() ? 'Salvando...' : 'Salvar observações desta venda' }}
                </ion-button>
              </div>
            </section>

            @if (canReturn() && (sale.status === 'FINALIZADA' || sale.status === 'PAGA' || sale.status === 'TROCA_PARCIAL')) {
              <div class="return-actions">
                <ion-button color="warning" fill="outline" (click)="operateReturn(sale, 'PARCIAL')">Devolução parcial</ion-button>
                <ion-button color="danger" fill="outline" (click)="operateReturn(sale, 'TOTAL')">Devolução total</ion-button>
                <ion-button fill="outline" (click)="operateReturn(sale, 'TROCA')">Trocar item</ion-button>
              </div>
            }
          </ion-card-content>
        </ion-card>
      }
      <apex-print-preview-modal />
    </main></ion-content>
  `,
  styles: [`
    .filter-bar{align-items:center;background:var(--apex-bg-surface);border:1px solid var(--apex-border);border-radius:8px;display:grid;gap:8px;grid-template-columns:minmax(260px,1fr) 220px auto;margin-bottom:12px;padding:8px}.filter-bar ion-searchbar{padding:0}td small{color:var(--apex-muted);display:block;font-size:.74rem;margin-top:3px}.detail-card{margin-top:12px}.stack{display:grid;gap:12px}.detail-grid{display:grid;gap:8px;grid-template-columns:repeat(4,1fr)}.detail-grid span{background:var(--apex-card-muted);border:1px solid var(--apex-border);border-radius:8px;padding:10px}.detail-grid small,.detail-grid strong{display:block}.detail-grid small{color:var(--apex-muted)}.subblock{border:1px solid var(--apex-border);border-radius:10px;display:grid;gap:8px;padding:12px}.logistics-detail-head{align-items:center;display:flex;flex-wrap:wrap;gap:8px;justify-content:space-between}.payments-list{display:grid;gap:6px}.payment-row{align-items:center;border-bottom:1px solid var(--apex-border);display:flex;justify-content:space-between;padding:6px 0}.payment-row small{color:var(--apex-muted);display:block}.muted-note{color:var(--apex-muted);font-size:.82rem;margin:0}.return-actions,.print-row{display:flex;flex-wrap:wrap;gap:8px;margin-top:4px}.receipt-preview{background:var(--apex-bg-input);border:1px solid var(--apex-border);border-radius:8px;font-size:.76rem;margin:0;max-height:220px;overflow:auto;padding:10px}@media(max-width:800px){.filter-bar,.detail-grid{grid-template-columns:1fr}}
  `]
})
export class SalesHistoryPage {
  private readonly api = inject(ApexApiService);
  private readonly router = inject(Router);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly printService = inject(CommercialDocumentPrintService);
  readonly sales = signal<Venda[]>([]); readonly selected = signal<Venda | null>(null); readonly saleSchedules = signal<AgendamentoEntrega[]>([]); readonly loading = signal(false); readonly savingNotes = signal(false); readonly message = signal(''); readonly error = signal(false); readonly receiptPreview = signal('');
  readonly money = currency; readonly asDate = date; readonly scheduleStatusLabel = agendamentoStatusLabel; query = ''; status = '';
  editObservacao = '';
  editObservacaoEntrega = '';
  editObservacaoFinanceira = '';
  readonly statuses: VendaStatus[] = ['EM_ATENDIMENTO', 'AGUARDANDO_CAIXA', 'EM_PAGAMENTO', 'PAGA', 'FINALIZADA', 'CANCELADA', 'DEVOLVIDA', 'TROCA_PARCIAL', 'TROCA_TOTAL'];
  readonly canReturn = computed(() => this.session.hasAnyRole(['ROLE_SYSADMIN', 'ROLE_DONO_GERENTE', 'ROLE_DONO', 'ROLE_ADMIN', 'ROLE_GERENTE']));
  constructor() {
    addIcons({ 'download-outline': downloadOutline });
    this.load();
  }
  ionViewWillEnter(): void { this.load(); }
  load(): void { this.loading.set(true); this.error.set(false); this.api.salesHistory(this.query, this.status).pipe(catchError((e) => { this.message.set(e?.error?.detail || 'Não foi possível consultar o histórico.'); this.error.set(true); return of([]); }), finalize(() => this.loading.set(false))).subscribe((value) => { this.sales.set(value); if (!this.error()) this.message.set(`${value.length} venda(s) encontrada(s).`); }); }
  select(sale: Venda): void {
    this.selected.set(sale);
    this.receiptPreview.set('');
    this.editObservacao = sale.observacao ?? '';
    this.editObservacaoEntrega = sale.observacaoEntrega ?? '';
    this.editObservacaoFinanceira = sale.observacaoFinanceira ?? '';
    this.saleSchedules.set([]);
    this.api.listarAgendamentosPorVenda?.(sale.idVenda)
      ?.pipe(catchError(() => of([] as AgendamentoEntrega[])))
      .subscribe((rows) => this.saleSchedules.set(rows));
  }

  deliveryBadgeLabel(tipo?: ModalidadeEntrega): string {
    if (tipo === 'ENTREGA_DOMICILIO') return 'Entrega Domicílio';
    if (tipo === 'RETIRADA_EXPEDICAO') return 'Retira Expedição';
    return 'No Ato';
  }

  goToScheduleOrder(vendaId: number): void {
    void this.router.navigate(['/logistics/pending-orders'], { queryParams: { vendaId } });
  }

  openSalePrintPreview(sale: Venda): void {
    const doc = this.printService.fromSale(sale, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor PDV',
      companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
      isSegundaVia: true,
      titleOverride: `REIMPRESSÃO ${sale.numeroVenda || '#' + sale.idVenda}`
    });
    this.printService.openPreview(doc, '80MM');
  }

  downloadSalePdf(sale: Venda): void {
    const doc = this.printService.fromSale(sale, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor PDV',
      companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
      isSegundaVia: true
    });
    this.printService
      .downloadPdf(doc, '80MM')
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Falha ao baixar comprovante PDF.').message);
          return of(null);
        }),
        finalize(() => this.printService.downloadingPdf.set(false))
      )
      .subscribe((blob) => {
        if (blob) {
          this.toast.success('Comprovante PDF baixado.');
        }
      });
  }

  async reprintSaleReceipt(sale: Venda): Promise<void> {
    const doc = this.printService.fromSale(sale, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor PDV',
      companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
      isSegundaVia: true,
      titleOverride: `REIMPRESSAO ${sale.numeroVenda || '#' + sale.idVenda}`
    });
    const res = await this.printService.printEscPos(doc, { format: '80MM', openDrawer: false });
    this.receiptPreview.set(res.previewText);
    this.toast.success(res.simulated ? 'Segunda via gerada no simulador ESC/POS.' : 'Segunda via enviada para impressora.');
  }

  saveObservations(sale: Venda): void {
    this.savingNotes.set(true);
    this.api.updateVendaObservacoes(sale.idVenda, {
      observacao: this.editObservacao,
      observacaoEntrega: this.editObservacaoEntrega,
      observacaoFinanceira: this.editObservacaoFinanceira
    })
      .pipe(
        catchError((e) => {
          this.message.set(e?.error?.detail || 'Não foi possível atualizar as observações da venda.');
          this.error.set(true);
          return of(null);
        }),
        finalize(() => this.savingNotes.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.selected.set(updated);
        this.sales.update((rows) => rows.map((r) => (r.idVenda === updated.idVenda ? updated : r)));
        this.error.set(false);
        this.message.set(`Observações da venda #${updated.idVenda} atualizadas.`);
        this.toast.success('Observações da venda salvas.');
      });
  }
  async operateReturn(sale: Venda, tipo: VendaDevolucaoRequest['tipo']): Promise<void> {
    const actionLabel = tipo === 'TROCA' ? 'Troca de item' : tipo === 'PARCIAL' ? 'Devolução parcial' : 'Devolução total';
    const motivo = await this.dialog.prompt({
      title: `${actionLabel} · Venda #${sale.idVenda}`,
      message: 'Informe o motivo operacional para registrar a movimentação auditável.',
      label: 'Motivo obrigatório',
      placeholder: 'Descreva o motivo...',
      required: true,
      requiredMessage: 'Motivo obrigatório.',
      confirmLabel: 'Continuar',
      cancelLabel: 'Cancelar',
      tone: tipo === 'TOTAL' ? 'danger' : 'warning'
    });
    if (!motivo) {
      this.message.set('Motivo obrigatório.');
      this.error.set(true);
      return;
    }

    let itens: VendaDevolucaoRequest['itens'];
    if (tipo === 'TOTAL') {
      itens = sale.itens.map((item) => ({ produtoOriginalId: item.produtoId, quantidade: item.quantidade }));
    } else {
      const produtoPrompt = await this.dialog.prompt({
        title: `${actionLabel} · Produto de origem`,
        label: 'ID do produto original',
        initialValue: String(sale.itens[0]?.produtoId ?? ''),
        required: true,
        confirmLabel: 'Avançar',
        cancelLabel: 'Cancelar'
      });
      const produtoId = Number(produtoPrompt);
      if (!produtoPrompt || !Number.isFinite(produtoId) || produtoId <= 0) return;

      const qtdPrompt = await this.dialog.prompt({
        title: `${actionLabel} · Quantidade`,
        label: 'Quantidade a movimentar',
        initialValue: '1',
        required: true,
        confirmLabel: tipo === 'TROCA' ? 'Avançar' : 'Confirmar',
        cancelLabel: 'Cancelar'
      });
      const quantidade = Number(qtdPrompt);
      if (!qtdPrompt || !Number.isFinite(quantidade) || quantidade < 1) return;

      let produtoNovoId: number | undefined;
      if (tipo === 'TROCA') {
        const novoPrompt = await this.dialog.prompt({
          title: 'Troca · Novo produto',
          label: 'ID do novo produto substituto',
          required: true,
          confirmLabel: 'Confirmar troca',
          cancelLabel: 'Cancelar'
        });
        produtoNovoId = Number(novoPrompt);
        if (!novoPrompt || !Number.isFinite(produtoNovoId) || produtoNovoId <= 0) return;
      }
      itens = [{ produtoOriginalId: produtoId, produtoNovoId, quantidade }];
    }

    this.loading.set(true);
    this.api.returnSale(sale.idVenda, { tipo, motivo, itens }).pipe(
      catchError((e) => {
        this.message.set(e?.error?.detail || 'Troca/devolução não concluída.');
        this.error.set(true);
        return of(null);
      }),
      finalize(() => this.loading.set(false))
    ).subscribe((result) => {
      if (!result) return;
      this.message.set(`${tipo} registrada com vínculo à venda original.`);
      this.error.set(false);
      this.selected.set(null);
      this.load();
    });
  }
}
