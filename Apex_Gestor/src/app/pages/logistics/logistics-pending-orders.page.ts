import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonContent,
  IonIcon
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApiTransportService } from '../../core/api/api-transport.service';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  CriarAgendamentoRequest,
  DisponibilidadeDia,
  DisponibilidadeSlotResponse,
  JanelaAtendimento,
  ModalidadeEntrega,
  PedidoPendenteItemSaldo,
  PedidoPendenteLogistica,
  RegiaoEntrega,
  RotaEntrega,
  groupDisponibilidadeByDay
} from '../../core/models/logistics.models';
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

interface SplitLotDraft {
  localId: number;
  modalidade: ModalidadeEntrega;
  dataAgendada: string;
  janelaId: number | null;
  regiaoId: number | null;
  rotaId: number | null;
  destinatarioNome: string;
  destinatarioTelefone: string;
  enderecoResumo: string;
  quantidades: Record<number, number | undefined>;
  disponibilidade: DisponibilidadeDia | null;
}

function isoDatePlusDays(days: number): string {
  return new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);
}

@Component({
  selector: 'app-logistics-pending-orders',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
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
  styleUrl: './logistics-shared.css',
  styles: [`
    .po-order-row {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-subtle);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 8px;
      padding: 12px;
    }
    .po-order-row.is-selected {
      border-color: var(--apex-brand-primary);
      box-shadow: 0 0 0 1px var(--apex-brand-primary);
    }
    .po-order-head {
      align-items: center;
      display: flex;
      gap: 10px;
      justify-content: space-between;
    }
    .po-lot-card {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 10px;
      padding: 12px;
    }
    .po-qty-input {
      width: 96px;
    }
    .po-neg {
      color: var(--apex-status-danger);
      font-weight: 700;
    }
  `],
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 1"
          title="Pedidos Pendentes e Divisão de Entregas"
          subtitle="Selecione um pedido com saldo pendente para agendar integralmente ou dividir em múltiplas entregas (ex.: 40% / 30% / 30%) com validação de saldo em tempo real."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="goToSchedules()">
            <ion-icon slot="start" name="calendar-outline" aria-hidden="true"></ion-icon>
            Ver Agenda
          </ion-button>
          <ion-button fill="outline" type="button" (click)="loadAll()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        <apex-error-summary
          title="Não foi possível concluir o agendamento"
          [message]="errorMessage()"
          [traceId]="errorTraceId()"
        />

        @if (loading()) {
          <ion-card class="data-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="42%" />
              <apex-skeleton height="56px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          <section class="log-grid-2">
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Pedidos com saldo pendente ({{ filteredPedidos().length }})</h2>
                  <input
                    type="search"
                    class="apex-filter-select"
                    placeholder="Buscar venda ou cliente..."
                    aria-label="Filtrar pedidos pendentes"
                    [(ngModel)]="search"
                  />
                </div>

                @if (filteredPedidos().length === 0) {
                  <apex-empty-state
                    icon="clipboard-outline"
                    title="Nenhum pedido pendente"
                    description="Todos os pedidos desta filial já foram integralmente agendados ou entregues."
                  />
                } @else {
                  <div class="stack">
                    @for (ped of filteredPedidos(); track ped.vendaId) {
                      <article
                        class="po-order-row"
                        [class.is-selected]="selectedOrder()?.vendaId === ped.vendaId"
                      >
                        <div class="po-order-head">
                          <div class="apex-cell-primary">
                            <strong>{{ ped.numeroVenda || ('Venda #' + ped.vendaId) }} · {{ ped.clienteNome }}</strong>
                            <small>
                              {{ asDate(ped.dataVenda) }} · Saldo {{ ped.saldoPendenteTotal }}
                              @if (ped.valorTotal !== null && ped.valorTotal !== undefined) { · Total {{ money(ped.valorTotal) }} }
                              @if ((ped.valorFrete ?? 0) > 0) { · Frete {{ money(ped.valorFrete!) }} }
                              @if (ped.enderecoResumo) { · {{ ped.enderecoResumo }} }
                            </small>
                          </div>
                          <div class="table-actions">
                            <apex-status-badge tone="warning">{{ ped.statusVenda }}</apex-status-badge>
                            <ion-button size="small" type="button" (click)="selectOrder(ped)">
                              {{ selectedOrder()?.vendaId === ped.vendaId ? 'Selecionado' : 'Programar' }}
                            </ion-button>
                          </div>
                        </div>
                        <div class="log-chip-list">
                          @for (it of ped.itens; track it.produtoId) {
                            <span class="apex-pill apex-pill--info">
                              {{ it.descricaoProduto }}: saldo {{ it.saldoPendente }}/{{ it.quantidadeVendida }} {{ it.unidadeMedida || 'UN' }}
                            </span>
                          }
                        </div>
                      </article>
                    }
                  </div>
                }
              </ion-card-content>
            </ion-card>

            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                @if (selectedOrder(); as order) {
                  <div class="apex-section-head">
                    <h2>Assistente · {{ order.numeroVenda || ('#' + order.vendaId) }}</h2>
                    <div class="table-actions">
                      <ion-button size="small" fill="outline" type="button" (click)="applyFullBalancePreset()">
                        100% Integral
                      </ion-button>
                      <ion-button size="small" fill="outline" type="button" (click)="applySplit403030Preset()">
                        Split 40/30/30
                      </ion-button>
                    </div>
                  </div>

                  @if (order.observacaoEntrega) {
                    <div class="apex-banner is-info">
                      <ion-icon name="alert-circle-outline" aria-hidden="true"></ion-icon>
                      <div>
                        <strong>Observação de entrega da venda</strong>
                        <p>{{ order.observacaoEntrega }}</p>
                      </div>
                    </div>
                  }

                  <div class="table-wrap">
                    <table>
                      <thead>
                        <tr>
                          <th>Produto</th>
                          <th>Saldo pend.</th>
                          <th>Alocado</th>
                          <th>Restante</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (item of order.itens; track item.produtoId) {
                          @let alocado = allocatedForItem(item.produtoId);
                          @let restante = remainingForItem(item);
                          <tr>
                            <td>
                              <div class="apex-cell-primary">
                                <strong>{{ item.descricaoProduto }}</strong>
                                <small>{{ item.unidadeMedida || 'UN' }} · Vendido {{ item.quantidadeVendida }} · Agendado {{ item.quantidadeAgendada }}</small>
                              </div>
                            </td>
                            <td class="apex-mono">{{ item.saldoPendente }}</td>
                            <td class="apex-mono">{{ alocado }}</td>
                            <td class="apex-mono" [class.po-neg]="restante < 0">{{ restante }}</td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </div>

                  @if (hasNegativeBalance()) {
                    <div class="apex-banner is-warning" role="alert">
                      <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                      <span>A soma alocada nos lotes excede o saldo pendente de um ou mais itens. Ajuste as quantidades antes de confirmar.</span>
                    </div>
                  }

                  <div class="stack">
                    @for (lot of lots(); track lot.localId; let idx = $index) {
                      <section class="po-lot-card">
                        <div class="po-order-head">
                          <strong>Entrega / Retirada #{{ idx + 1 }}</strong>
                          @if (lots().length > 1) {
                            <ion-button size="small" fill="clear" color="danger" type="button" (click)="removeLot(lot.localId)">
                              Remover lote
                            </ion-button>
                          }
                        </div>

                        <div class="log-form-grid">
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-mod-' + lot.localId">Modalidade</label>
                            <select
                              [id]="'lot-mod-' + lot.localId"
                              class="apex-field-control"
                              [(ngModel)]="lot.modalidade"
                              (ngModelChange)="refreshLotAvailability(lot)"
                            >
                              <option value="ENTREGA_DOMICILIO">Entrega em Domicílio</option>
                              <option value="RETIRADA_EXPEDICAO">Retira na Expedição</option>
                              <option value="RETIRADA_IMEDIATA">Retirada no Ato</option>
                            </select>
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-data-' + lot.localId">Data agendada</label>
                            <input
                              [id]="'lot-data-' + lot.localId"
                              type="date"
                              class="apex-field-control"
                              [(ngModel)]="lot.dataAgendada"
                              (ngModelChange)="refreshLotAvailability(lot)"
                            />
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-jan-' + lot.localId">Janela</label>
                            <select [id]="'lot-jan-' + lot.localId" class="apex-field-control" [(ngModel)]="lot.janelaId">
                              <option [ngValue]="null">Sem janela específica</option>
                              @for (j of janelas(); track j.id ?? j.codigo) {
                                <option [ngValue]="j.id">{{ j.nome }} ({{ j.horaInicio }}-{{ j.horaFim }})</option>
                              }
                            </select>
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-reg-' + lot.localId">Região</label>
                            <select
                              [id]="'lot-reg-' + lot.localId"
                              class="apex-field-control"
                              [(ngModel)]="lot.regiaoId"
                              (ngModelChange)="refreshLotAvailability(lot)"
                            >
                              <option [ngValue]="null">Região padrão</option>
                              @for (r of regioes(); track r.id ?? r.codigo) {
                                <option [ngValue]="r.id">{{ r.nome }}</option>
                              }
                            </select>
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-rota-' + lot.localId">Rota (opcional)</label>
                            <select [id]="'lot-rota-' + lot.localId" class="apex-field-control" [(ngModel)]="lot.rotaId">
                              <option [ngValue]="null">Definir no planejamento</option>
                              @for (rt of rotas(); track rt.id ?? rt.codigo) {
                                <option [ngValue]="rt.id">{{ rt.codigo }} · {{ rt.nome }}</option>
                              }
                            </select>
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-dest-' + lot.localId">Destinatário</label>
                            <input [id]="'lot-dest-' + lot.localId" type="text" maxlength="120" class="apex-field-control" [(ngModel)]="lot.destinatarioNome" />
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-tel-' + lot.localId">Telefone contato</label>
                            <input [id]="'lot-tel-' + lot.localId" type="text" maxlength="20" class="apex-field-control" [(ngModel)]="lot.destinatarioTelefone" />
                          </div>
                          <div class="apex-field-group">
                            <label class="apex-field-label" [for]="'lot-end-' + lot.localId">Resumo do endereço</label>
                            <input [id]="'lot-end-' + lot.localId" type="text" maxlength="500" class="apex-field-control" [(ngModel)]="lot.enderecoResumo" placeholder="Ex.: Rua A, 123 - Centro" />
                          </div>
                        </div>

                        @if (lot.disponibilidade; as disp) {
                          <p class="log-muted">
                            @if (disp.bloqueado) {
                              <span class="po-neg">Data bloqueada: {{ disp.motivoBloqueio || 'Indisponível' }}</span>
                            } @else {
                              Disponibilidade em {{ disp.dataEntrega }}: {{ disp.slots.length }} janela(s) consultada(s).
                            }
                          </p>
                        }

                        <div class="stack">
                          @for (item of order.itens; track item.produtoId) {
                            <div class="surface-row">
                              <div>
                                <strong>{{ item.descricaoProduto }}</strong>
                                <span>Saldo máx.: {{ item.saldoPendente }} {{ item.unidadeMedida || 'UN' }}</span>
                              </div>
                              <input
                                type="number"
                                min="0"
                                [max]="item.saldoPendente"
                                step="0.001"
                                class="apex-field-control po-qty-input"
                                [ngModel]="lot.quantidades[item.produtoId] ?? 0"
                                (ngModelChange)="setLotQty(lot, item.produtoId, $event)"
                                [attr.aria-label]="'Quantidade de ' + item.descricaoProduto + ' na entrega ' + (idx + 1)"
                              />
                            </div>
                          }
                        </div>
                      </section>
                    }
                  </div>

                  <div class="log-actions-row">
                    <ion-button fill="outline" type="button" (click)="addEmptyLot()">
                      + Adicionar entrega (Split)
                    </ion-button>
                    <ion-button
                      type="button"
                      [disabled]="saving() || !canSubmitLots()"
                      (click)="submitLots()"
                    >
                      {{ saving() ? 'Agendando...' : 'Confirmar ' + lots().length + ' agendamento(s)' }}
                    </ion-button>
                  </div>
                } @else {
                  <apex-empty-state
                    icon="calendar-outline"
                    title="Selecione um pedido ao lado"
                    description="Escolha um pedido pago ou pendente para programar entrega integral ou dividida."
                  />
                }
              </ion-card-content>
            </ion-card>
          </section>
        }
      </main>
    </ion-content>
  `
})
export class LogisticsPendingOrdersPage {
  private readonly api = inject(LogisticsApiService);
  private readonly transport = inject(ApiTransportService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toast = inject(ToastService);

  readonly money = currency;
  readonly asDate = date;

  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística e Entregas', link: '/logistics/schedules' },
    { label: 'Pedidos Pendentes' }
  ];

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly pedidos = signal<PedidoPendenteLogistica[]>([]);
  readonly selectedOrder = signal<PedidoPendenteLogistica | null>(null);
  readonly lots = signal<SplitLotDraft[]>([]);

  readonly janelas = signal<JanelaAtendimento[]>([]);
  readonly regioes = signal<RegiaoEntrega[]>([]);
  readonly rotas = signal<RotaEntrega[]>([]);

  search = '';
  private nextLotId = 1;
  private requestedVendaId: number | null = null;

  readonly filteredPedidos = computed(() => {
    const q = this.search.trim().toLowerCase();
    return this.pedidos().filter(
      (p) =>
        !q ||
        p.clienteNome.toLowerCase().includes(q) ||
        (p.numeroVenda ?? '').toLowerCase().includes(q) ||
        String(p.vendaId).includes(q)
    );
  });

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const vendaId = Number(params.get('vendaId') ?? 0);
      this.requestedVendaId = Number.isFinite(vendaId) && vendaId > 0 ? vendaId : null;
      if (this.requestedVendaId && this.pedidos().length > 0) {
        const found = this.pedidos().find((p) => p.vendaId === this.requestedVendaId);
        if (found) {
          this.selectOrder(found);
        }
      }
    });
    this.loadAll();
  }

  loadAll(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    forkJoin({
      pedidos: this.api.listarPedidosPendentes().pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao carregar pedidos pendentes.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of([] as PedidoPendenteLogistica[]);
        })
      ),
      janelas: this.api.listJanelas().pipe(catchError(() => of([] as JanelaAtendimento[]))),
      regioes: this.api.listRegioes().pipe(catchError(() => of([] as RegiaoEntrega[]))),
      rotas: this.api.listRotas().pipe(catchError(() => of([] as RotaEntrega[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ pedidos, janelas, regioes, rotas }) => {
        this.pedidos.set(pedidos);
        this.janelas.set(janelas.filter((j) => j.ativo));
        this.regioes.set(regioes.filter((r) => r.ativo));
        this.rotas.set(rotas.filter((rt) => rt.ativo));

        if (this.requestedVendaId) {
          const match = pedidos.find((p) => p.vendaId === this.requestedVendaId);
          if (match) {
            this.selectOrder(match);
            this.requestedVendaId = null;
          }
        }
      });
  }

  selectOrder(order: PedidoPendenteLogistica): void {
    this.selectedOrder.set(order);
    this.applyFullBalancePreset();
  }

  applyFullBalancePreset(): void {
    const order = this.selectedOrder();
    if (!order) return;
    const qtyMap: Record<number, number> = {};
    for (const item of order.itens) {
      qtyMap[item.produtoId] = Math.max(0, Number(item.saldoPendente || 0));
    }
    const lot = this.createLotDraft(1, qtyMap, order);
    this.lots.set([lot]);
    this.refreshLotAvailability(lot);
  }

  applySplit403030Preset(): void {
    const order = this.selectedOrder();
    if (!order) return;
    const weights = [0.4, 0.3, 0.3];
    const drafts: SplitLotDraft[] = weights.map((w, idx) => {
      const qtyMap: Record<number, number> = {};
      for (const item of order.itens) {
        const total = Math.max(0, Number(item.saldoPendente || 0));
        if (idx < weights.length - 1) {
          const slice = Number((total * w).toFixed(3));
          qtyMap[item.produtoId] = Number.isInteger(total) ? Math.floor(total * w) : slice;
        } else {
          const prevSum = Number((0.4 * total + 0.3 * total).toFixed(3));
          const prevFloor = Number.isInteger(total)
            ? Math.floor(total * 0.4) + Math.floor(total * 0.3)
            : prevSum;
          qtyMap[item.produtoId] = Math.max(0, Number((total - prevFloor).toFixed(3)));
        }
      }
      return this.createLotDraft(idx + 1, qtyMap, order);
    });
    this.lots.set(drafts);
    drafts.forEach((lot) => this.refreshLotAvailability(lot));
  }

  addEmptyLot(): void {
    const order = this.selectedOrder();
    if (!order) return;
    const qtyMap: Record<number, number> = {};
    for (const item of order.itens) {
      qtyMap[item.produtoId] = Math.max(0, this.remainingForItem(item));
    }
    const lot = this.createLotDraft(this.lots().length + 1, qtyMap, order);
    this.lots.update((list) => [...list, lot]);
    this.refreshLotAvailability(lot);
  }

  removeLot(localId: number): void {
    if (this.lots().length <= 1) return;
    this.lots.update((list) => list.filter((l) => l.localId !== localId));
  }

  setLotQty(lot: SplitLotDraft, produtoId: number, raw: number): void {
    const val = Math.max(0, Number(raw) || 0);
    lot.quantidades = { ...lot.quantidades, [produtoId]: val };
    this.lots.update((list) => [...list]);
  }

  allocatedForItem(produtoId: number): number {
    const sum = this.lots().reduce((acc, lot) => acc + Math.max(0, Number(lot.quantidades[produtoId] || 0)), 0);
    return Number(sum.toFixed(4));
  }

  remainingForItem(item: PedidoPendenteItemSaldo): number {
    return Number((Number(item.saldoPendente || 0) - this.allocatedForItem(item.produtoId)).toFixed(4));
  }

  hasNegativeBalance(): boolean {
    const order = this.selectedOrder();
    if (!order) return false;
    return order.itens.some((item) => this.remainingForItem(item) < -0.0001);
  }

  canSubmitLots(): boolean {
    const order = this.selectedOrder();
    const list = this.lots();
    if (!order || list.length === 0 || this.hasNegativeBalance()) {
      return false;
    }
    return list.every((lot) => {
      const hasQty = Object.values(lot.quantidades).some((q) => Number(q) > 0);
      return hasQty && Boolean(lot.dataAgendada) && !lot.disponibilidade?.bloqueado;
    });
  }

  refreshLotAvailability(lot: SplitLotDraft): void {
    if (!lot.dataAgendada) return;
    this.api
      .consultarDisponibilidade({
        dataInicio: lot.dataAgendada,
        dataFim: lot.dataAgendada,
        regiaoId: lot.regiaoId,
        modalidade: lot.modalidade
      })
      .pipe(catchError(() => of([] as DisponibilidadeSlotResponse[])))
      .subscribe((slots) => {
        const days = groupDisponibilidadeByDay(slots);
        lot.disponibilidade = days[0] ?? null;
        this.lots.update((list) => [...list]);
      });
  }

  submitLots(): void {
    const order = this.selectedOrder();
    if (!order || !this.canSubmitLots() || this.saving()) return;

    const requests = this.lots().map((lot) => {
      const itens = Object.entries(lot.quantidades)
        .filter(([, q]) => Number(q) > 0)
        .map(([produtoId, quantidade]) => ({
          produtoId: Number(produtoId),
          quantidade: Number(quantidade),
          modalidade: lot.modalidade
        }));
      const payload: CriarAgendamentoRequest = {
        vendaId: order.vendaId,
        modalidade: lot.modalidade,
        dataAgendada: lot.dataAgendada,
        janelaId: lot.janelaId,
        regiaoId: lot.regiaoId,
        rotaId: lot.rotaId,
        enderecoEntregaId: order.enderecoEntregaId ?? null,
        destinatarioNome: lot.destinatarioNome.trim() || undefined,
        destinatarioTelefone: lot.destinatarioTelefone.trim() || undefined,
        enderecoResumo: lot.enderecoResumo.trim() || undefined,
        itens
      };
      return this.api.criarAgendamento(payload, this.transport.newIdempotencyKey());
    });

    this.saving.set(true);
    this.errorMessage.set('');
    forkJoin(requests)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Falha ao confirmar os agendamentos.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((created) => {
        if (!created) return;
        this.toast.success(`${created.length} agendamento(s) criado(s) com sucesso.`);
        this.selectedOrder.set(null);
        this.lots.set([]);
        this.loadAll();
      });
  }

  goToSchedules(): void {
    void this.router.navigate(['/logistics/schedules']);
  }

  private createLotDraft(
    dayOffset: number,
    quantidades: Record<number, number>,
    order: PedidoPendenteLogistica
  ): SplitLotDraft {
    return {
      localId: this.nextLotId++,
      modalidade: 'ENTREGA_DOMICILIO',
      dataAgendada: isoDatePlusDays(dayOffset),
      janelaId: this.janelas()[0]?.id ?? null,
      regiaoId: order.regiaoId ?? null,
      rotaId: null,
      destinatarioNome: order.clienteNome || '',
      destinatarioTelefone: '',
      enderecoResumo: order.enderecoResumo || '',
      quantidades,
      disponibilidade: null
    };
  }
}
