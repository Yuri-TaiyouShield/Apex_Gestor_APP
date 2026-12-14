import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonContent,
  IonIcon
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  AgendamentoEntrega,
  DisponibilidadeDia,
  DisponibilidadeSlotResponse,
  JanelaAtendimento,
  ModalidadeEntrega,
  RegiaoEntrega,
  StatusAgendamento,
  groupDisponibilidadeByDay
} from '../../core/models/logistics.models';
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
import {
  LOGISTICS_CANCEL_ROLES,
  LOGISTICS_FLEET_ROLES,
  agendamentoStatusLabel,
  agendamentoStatusTone,
  modalidadeLabel,
  modalidadeTone
} from './logistics.constants';

type ScheduleViewMode = 'lista' | 'diaria' | 'semanal' | 'mensal';

interface CalendarDayCell {
  isoDate: string;
  dayNumber: number;
  inCurrentMonth: boolean;
  items: AgendamentoEntrega[];
}

function addDaysIso(isoDate: string, days: number): string {
  const base = new Date(`${isoDate}T12:00:00Z`);
  base.setUTCDate(base.getUTCDate() + days);
  return base.toISOString().slice(0, 10);
}

@Component({
  selector: 'app-logistics-schedules',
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
    .cal-week-grid, .cal-month-grid {
      display: grid;
      gap: 8px;
      grid-template-columns: repeat(7, minmax(0, 1fr));
    }
    .cal-weekday-head {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-2xs);
      font-weight: 750;
      padding: 4px 6px;
      text-align: center;
      text-transform: uppercase;
    }
    .cal-day-cell {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-subtle);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 6px;
      min-height: 112px;
      padding: 8px;
      align-content: start;
    }
    .cal-day-cell.is-outside {
      opacity: 0.45;
    }
    .cal-day-cell.is-selected {
      border-color: var(--apex-brand-primary);
      box-shadow: 0 0 0 1px var(--apex-brand-primary);
    }
    .cal-day-num {
      align-items: center;
      display: flex;
      font-size: var(--apex-font-size-xs);
      font-weight: 700;
      justify-content: space-between;
    }
    .cal-event-chip {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-default);
      border-left: 3px solid var(--apex-brand-primary);
      border-radius: var(--apex-radius-sm);
      display: grid;
      font-size: 0.72rem;
      gap: 2px;
      padding: 4px 6px;
    }
    .cal-day-slots {
      display: grid;
      gap: 12px;
      grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
    }
    .slot-card {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 8px;
      padding: 12px;
    }
    @media (max-width: 960px) {
      .cal-week-grid, .cal-month-grid {
        grid-template-columns: 1fr;
      }
      .cal-weekday-head {
        display: none;
      }
    }
  `],
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 1"
          title="Agenda de Entregas e Disponibilidade"
          subtitle="Acompanhe entregas e retiradas na fila ou nas visões Diária, Semanal e Mensal com consulta de capacidade por janela."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goToPendingOrders()">
            <ion-icon slot="start" name="clipboard-outline" aria-hidden="true"></ion-icon>
            Pedidos Pendentes
          </ion-button>
          <ion-button type="button" (click)="loadAll()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        <nav class="log-tabs" role="tablist" aria-label="Modos de visualização da agenda">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="viewMode() === 'lista'"
            [attr.aria-selected]="viewMode() === 'lista'"
            (click)="viewMode.set('lista')"
          >
            <ion-icon name="list-outline" aria-hidden="true"></ion-icon>
            Lista ({{ agendamentos().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="viewMode() === 'diaria'"
            [attr.aria-selected]="viewMode() === 'diaria'"
            (click)="viewMode.set('diaria')"
          >
            <ion-icon name="today-outline" aria-hidden="true"></ion-icon>
            Diária
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="viewMode() === 'semanal'"
            [attr.aria-selected]="viewMode() === 'semanal'"
            (click)="viewMode.set('semanal')"
          >
            <ion-icon name="calendar-outline" aria-hidden="true"></ion-icon>
            Semanal
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="viewMode() === 'mensal'"
            [attr.aria-selected]="viewMode() === 'mensal'"
            (click)="viewMode.set('mensal')"
          >
            <ion-icon name="grid-outline" aria-hidden="true"></ion-icon>
            Mensal
          </button>
        </nav>

        <section class="log-filter-bar" aria-label="Filtros da agenda logística">
          <div class="apex-field-group">
            <label class="apex-field-label" for="sch-base-date">Data base</label>
            <input id="sch-base-date" type="date" class="apex-field-control" [(ngModel)]="baseDate" (ngModelChange)="onDateChanged()" />
          </div>
          <div class="apex-field-group">
            <label class="apex-field-label" for="sch-q">Buscar</label>
            <input
              id="sch-q"
              type="search"
              class="apex-field-control"
              placeholder="Código, destinatário ou endereço..."
              [(ngModel)]="filterQuery"
              (keyup.enter)="loadAll()"
            />
          </div>
          <div class="apex-field-group">
            <label class="apex-field-label" for="sch-regiao">Região</label>
            <select id="sch-regiao" class="apex-field-control" [(ngModel)]="filterRegiaoId" (ngModelChange)="loadAll()">
              <option [ngValue]="null">Todas as regiões</option>
              @for (r of regioes(); track r.id ?? r.codigo) {
                <option [ngValue]="r.id">{{ r.nome }}</option>
              }
            </select>
          </div>
          <div class="apex-field-group">
            <label class="apex-field-label" for="sch-status">Situação</label>
            <select id="sch-status" class="apex-field-control" [(ngModel)]="filterStatus" (ngModelChange)="loadAll()">
              <option value="">Todas</option>
              @for (st of statuses; track st) {
                <option [value]="st">{{ statusLabel(st) }}</option>
              }
            </select>
          </div>
          <div class="apex-field-group">
            <label class="apex-field-label" for="sch-mod">Modalidade</label>
            <select id="sch-mod" class="apex-field-control" [(ngModel)]="filterModalidade" (ngModelChange)="loadAll()">
              <option value="">Todas</option>
              <option value="ENTREGA_DOMICILIO">Entrega Domicílio</option>
              <option value="RETIRADA_EXPEDICAO">Retira Expedição</option>
              <option value="RETIRADA_IMEDIATA">Retirada no Ato</option>
            </select>
          </div>
        </section>

        <apex-error-summary
          title="Erro ao consultar ou atualizar agenda"
          [message]="errorMessage()"
          [traceId]="errorTraceId()"
        />

        @if (disponibilidadeDia(); as disp) {
          <ion-card class="data-card">
            <ion-card-content class="log-card-pad">
              <div class="apex-section-head">
                <h2>Capacidade e disponibilidade em {{ asDate(disp.dataEntrega) }}</h2>
                <apex-status-badge [tone]="disp.bloqueado ? 'danger' : (disp.disponivel ? 'success' : 'warning')">
                  {{ disp.bloqueado ? ('Bloqueado: ' + (disp.motivoBloqueio || 'Feriado/Manutenção')) : (disp.disponivel ? 'Com vagas' : 'Lotado') }}
                </apex-status-badge>
              </div>
              <div class="log-kpi-strip">
                @for (slot of disp.slots; track slot.janelaId) {
                  <div class="slot-card">
                    <strong>{{ slot.janelaNome }} ({{ slot.horaInicio }}-{{ slot.horaFim }})</strong>
                    <span>
                      @if (slot.bloqueado) {
                        Bloqueado{{ slot.motivoBloqueio ? ': ' + slot.motivoBloqueio : '' }}
                      } @else {
                        Vagas: {{ slot.vagasRestantes }}/{{ slot.capacidadePedidos }}
                      }
                    </span>
                    <small class="log-muted">
                      Livre: {{ remainingWeightKg(slot) | number:'1.0-2' }} kg · {{ remainingVolumeM3(slot) | number:'1.0-3' }} m³
                    </small>
                  </div>
                }
              </div>
            </ion-card-content>
          </ion-card>
        }

        @if (rescheduleTarget(); as target) {
          <ion-card class="data-card">
            <ion-card-content class="apex-form-stack">
              <div class="apex-section-head">
                <h2>Reagendar #{{ target.id }} · {{ recipientLabel(target) }}</h2>
              </div>
              <div class="log-form-grid">
                <div class="apex-field-group">
                  <label class="apex-field-label" for="reag-data">Nova data <span class="apex-field-req">*</span></label>
                  <input id="reag-data" type="date" class="apex-field-control" [(ngModel)]="reagendarData" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="reag-jan">Nova janela</label>
                  <select id="reag-jan" class="apex-field-control" [(ngModel)]="reagendarJanelaId">
                    <option [ngValue]="null">Manter / Sem janela</option>
                    @for (j of janelas(); track j.id ?? j.codigo) {
                      <option [ngValue]="j.id">{{ j.nome }}</option>
                    }
                  </select>
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="reag-reg">Nova região</label>
                  <select id="reag-reg" class="apex-field-control" [(ngModel)]="reagendarRegiaoId">
                    <option [ngValue]="null">Manter / Sem região</option>
                    @for (r of regioes(); track r.id ?? r.codigo) {
                      <option [ngValue]="r.id">{{ r.nome }}</option>
                    }
                  </select>
                </div>
                <div class="apex-field-group span-full">
                  <label class="apex-field-label" for="reag-mot">Motivo do reagendamento <span class="apex-field-req">*</span></label>
                  <input id="reag-mot" type="text" maxlength="255" class="apex-field-control" [(ngModel)]="reagendarMotivo" placeholder="Ex.: Cliente solicitou alteração de turno" />
                </div>
              </div>
              <div class="log-actions-row">
                <ion-button fill="outline" type="button" (click)="rescheduleTarget.set(null)">Fechar</ion-button>
                <ion-button type="button" [disabled]="mutating()" (click)="confirmReschedule()">Confirmar reagendamento</ion-button>
              </div>
            </ion-card-content>
          </ion-card>
        }

        @if (loading()) {
          <ion-card class="data-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="64px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          @if (viewMode() === 'lista') {
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                @if (agendamentos().length === 0) {
                  <apex-empty-state
                    icon="calendar-outline"
                    title="Nenhum agendamento encontrado"
                    description="Ajuste os filtros ou programe entregas em Pedidos Pendentes."
                  />
                } @else {
                  <div class="table-wrap">
                    <table>
                      <thead>
                        <tr>
                          <th>Agendamento / Venda</th>
                          <th>Data / Janela</th>
                          <th>Destinatário / Endereço</th>
                          <th>Modalidade</th>
                          <th>Itens / Carga</th>
                          <th>Status</th>
                          <th>Ações</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (ag of agendamentos(); track ag.id) {
                          <tr>
                            <td>
                              <div class="apex-cell-primary">
                                <strong class="apex-mono">{{ ag.codigoAgendamento || ('#' + ag.id) }}</strong>
                                <small>{{ ag.numeroVenda || ('Venda #' + ag.vendaId) }}</small>
                              </div>
                            </td>
                            <td>
                              <div class="apex-cell-primary">
                                <span>{{ ag.dataAgendada ? asDate(ag.dataAgendada) : '-' }}</span>
                                <small>{{ ag.janelaNome || 'Sem janela' }}</small>
                              </div>
                            </td>
                            <td>
                              <div class="apex-cell-primary">
                                <strong>{{ recipientLabel(ag) }}</strong>
                                <small>{{ ag.enderecoResumo || ag.regiaoNome || '-' }}</small>
                              </div>
                            </td>
                            <td>
                              <apex-status-badge [tone]="modalTone(ag.modalidade)">
                                {{ modalLabel(ag.modalidade) }}
                              </apex-status-badge>
                            </td>
                            <td>
                              <div class="apex-cell-primary">
                                <span>{{ ag.itens.length }} item(ns) · {{ ag.pesoTotalKg ?? 0 }} kg</span>
                                <small>{{ itemsSummary(ag) }}</small>
                              </div>
                            </td>
                            <td>
                              <apex-status-badge [tone]="statusTone(ag.status)">
                                {{ statusLabel(ag.status) }}
                              </apex-status-badge>
                            </td>
                            <td>
                              <div class="table-actions">
                                @if (ag.status !== 'CANCELADO' && ag.status !== 'CONCLUIDO') {
                                  @if (canReschedule()) {
                                    <ion-button size="small" fill="outline" (click)="openReschedule(ag)">Reagendar</ion-button>
                                  }
                                  @if (canCancel()) {
                                    <ion-button size="small" fill="clear" color="danger" (click)="cancelSchedule(ag)">Cancelar</ion-button>
                                  }
                                }
                              </div>
                            </td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </div>
                }
              </ion-card-content>
            </ion-card>
          }

          @if (viewMode() === 'diaria') {
            <section class="cal-day-slots">
              @for (group of dailyGroupedSchedules(); track group.label) {
                <article class="slot-card">
                  <div class="apex-section-head">
                    <h2>{{ group.label }} ({{ group.items.length }})</h2>
                  </div>
                  @for (ag of group.items; track ag.id) {
                    <div class="cal-event-chip">
                      <strong>{{ recipientLabel(ag) }} · {{ ag.numeroVenda || ('#' + ag.vendaId) }}</strong>
                      <span>{{ modalLabel(ag.modalidade) }} · {{ statusLabel(ag.status) }}</span>
                      @if (ag.enderecoResumo) { <small>{{ ag.enderecoResumo }}</small> }
                    </div>
                  } @empty {
                    <p class="log-muted">Sem entregas programadas para esta janela.</p>
                  }
                </article>
              }
            </section>
          }

          @if (viewMode() === 'semanal') {
            <ion-card class="data-card">
              <ion-card-content class="log-card-pad">
                <div class="cal-week-grid">
                  @for (day of weekCells(); track day.isoDate) {
                    <article class="cal-day-cell" [class.is-selected]="day.isoDate === baseDate">
                      <div class="cal-day-num">
                        <span>{{ asDate(day.isoDate) }}</span>
                        <span class="apex-pill apex-pill--info">{{ day.items.length }}</span>
                      </div>
                      @for (ag of day.items; track ag.id) {
                        <div class="cal-event-chip">
                          <strong>{{ recipientLabel(ag) }}</strong>
                          <span>{{ ag.janelaNome || modalLabel(ag.modalidade) }}</span>
                          <small>{{ statusLabel(ag.status) }}</small>
                        </div>
                      }
                    </article>
                  }
                </div>
              </ion-card-content>
            </ion-card>
          }

          @if (viewMode() === 'mensal') {
            <ion-card class="data-card">
              <ion-card-content class="log-card-pad">
                <div class="cal-month-grid">
                  @for (wd of weekDayHeaders; track wd) {
                    <div class="cal-weekday-head">{{ wd }}</div>
                  }
                  @for (cell of monthCells(); track cell.isoDate) {
                    <article
                      class="cal-day-cell"
                      [class.is-outside]="!cell.inCurrentMonth"
                      [class.is-selected]="cell.isoDate === baseDate"
                    >
                      <div class="cal-day-num">
                        <span>{{ cell.dayNumber }}</span>
                        @if (cell.items.length > 0) {
                          <span class="apex-pill apex-pill--info">{{ cell.items.length }}</span>
                        }
                      </div>
                      @for (ag of cell.items.slice(0, 3); track ag.id) {
                        <div class="cal-event-chip">
                          <strong>{{ recipientLabel(ag) }}</strong>
                          <small>{{ statusLabel(ag.status) }}</small>
                        </div>
                      }
                      @if (cell.items.length > 3) {
                        <small class="log-muted">+{{ cell.items.length - 3 }} mais</small>
                      }
                    </article>
                  }
                </div>
              </ion-card-content>
            </ion-card>
          }
        }
      </main>
    </ion-content>
  `
})
export class LogisticsSchedulesPage {
  private readonly api = inject(LogisticsApiService);
  private readonly router = inject(Router);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  readonly session = inject(SessionService);

  readonly asDate = date;
  readonly modalLabel = modalidadeLabel;
  readonly modalTone = modalidadeTone;
  readonly statusLabel = agendamentoStatusLabel;
  readonly statusTone = agendamentoStatusTone;

  readonly canReschedule = computed(() => this.session.hasAnyRole(LOGISTICS_FLEET_ROLES));
  readonly canCancel = computed(() => this.session.hasAnyRole(LOGISTICS_CANCEL_ROLES));

  readonly breadcrumbs: readonly ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística e Entregas' },
    { label: 'Agenda de Entregas' }
  ];

  readonly weekDayHeaders = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom'];
  readonly statuses: readonly StatusAgendamento[] = [
    'AGENDADO',
    'REAGENDADO',
    'EM_SEPARACAO',
    'PRONTO_RETIRADA',
    'EM_ROTA',
    'CONCLUIDO',
    'CANCELADO'
  ];

  readonly viewMode = signal<ScheduleViewMode>('lista');
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly agendamentos = signal<AgendamentoEntrega[]>([]);
  readonly disponibilidadeDia = signal<DisponibilidadeDia | null>(null);
  readonly regioes = signal<RegiaoEntrega[]>([]);
  readonly janelas = signal<JanelaAtendimento[]>([]);

  readonly rescheduleTarget = signal<AgendamentoEntrega | null>(null);
  reagendarData = '';
  reagendarJanelaId: number | null = null;
  reagendarRegiaoId: number | null = null;
  reagendarMotivo = '';

  baseDate = new Date().toISOString().slice(0, 10);
  filterQuery = '';
  filterRegiaoId: number | null = null;
  filterStatus: StatusAgendamento | '' = '';
  filterModalidade: ModalidadeEntrega | '' = '';

  readonly dailyGroupedSchedules = computed(() => {
    const dayItems = this.agendamentos().filter((a) => (a.dataAgendada ?? '').slice(0, 10) === this.baseDate);
    const groups = new Map<string, AgendamentoEntrega[]>();
    for (const j of this.janelas()) {
      groups.set(j.nome, []);
    }
    for (const item of dayItems) {
      const key = item.janelaNome || 'Sem janela definida';
      const arr = groups.get(key) ?? [];
      arr.push(item);
      groups.set(key, arr);
    }
    return Array.from(groups.entries()).map(([label, items]) => ({ label, items }));
  });

  readonly weekCells = computed<CalendarDayCell[]>(() => {
    const byDate = this.groupByDate(this.agendamentos());
    const start = this.startOfWeekIso(this.baseDate);
    return Array.from({ length: 7 }, (_, i) => {
      const isoDate = addDaysIso(start, i);
      return {
        isoDate,
        dayNumber: Number(isoDate.slice(8, 10)),
        inCurrentMonth: true,
        items: byDate.get(isoDate) ?? []
      };
    });
  });

  readonly monthCells = computed<CalendarDayCell[]>(() => {
    const byDate = this.groupByDate(this.agendamentos());
    const monthPrefix = this.baseDate.slice(0, 7);
    const firstOfMonth = `${monthPrefix}-01`;
    const gridStart = this.startOfWeekIso(firstOfMonth);
    return Array.from({ length: 42 }, (_, i) => {
      const isoDate = addDaysIso(gridStart, i);
      return {
        isoDate,
        dayNumber: Number(isoDate.slice(8, 10)),
        inCurrentMonth: isoDate.startsWith(monthPrefix),
        items: byDate.get(isoDate) ?? []
      };
    });
  });

  constructor() {
    this.loadAll();
  }

  onDateChanged(): void {
    this.loadAll();
  }

  recipientLabel(ag: AgendamentoEntrega): string {
    return ag.destinatarioNome?.trim() || `Cliente #${ag.clienteId}`;
  }

  itemsSummary(ag: AgendamentoEntrega): string {
    if (!ag.itens?.length) return '-';
    return ag.itens
      .slice(0, 2)
      .map((i) => `${i.quantidadeSolicitada}× ${i.descricaoProduto || '#' + i.produtoId}`)
      .join(' · ');
  }

  remainingWeightKg(slot: DisponibilidadeSlotResponse): number {
    return Math.max(0, Number(slot.capacidadePesoKg ?? 0) - Number(slot.pesoAlocadoKg ?? 0));
  }

  remainingVolumeM3(slot: DisponibilidadeSlotResponse): number {
    return Math.max(0, Number(slot.capacidadeVolumeM3 ?? 0) - Number(slot.volumeAlocadoM3 ?? 0));
  }

  loadAll(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    const monthPrefix = this.baseDate.slice(0, 7);
    const dataInicio = `${monthPrefix}-01`;
    const dataFim = addDaysIso(dataInicio, 41);

    forkJoin({
      agendamentos: this.api
        .listarAgendamentos({
          dataInicio,
          dataFim,
          regiaoId: this.filterRegiaoId,
          status: this.filterStatus,
          modalidade: this.filterModalidade,
          q: this.filterQuery.trim() || undefined
        })
        .pipe(
          catchError((err) => {
            const parsed = parseApiError(err, 'Falha ao carregar agendamentos.');
            this.errorMessage.set(parsed.message);
            this.errorTraceId.set(parsed.traceId);
            return of([] as AgendamentoEntrega[]);
          })
        ),
      disponibilidade: this.api
        .consultarDisponibilidade({
          dataInicio: this.baseDate,
          dataFim: this.baseDate,
          regiaoId: this.filterRegiaoId,
          modalidade: this.filterModalidade || undefined
        })
        .pipe(catchError(() => of([] as DisponibilidadeSlotResponse[]))),
      regioes: this.api.listRegioes().pipe(catchError(() => of([] as RegiaoEntrega[]))),
      janelas: this.api.listJanelas().pipe(catchError(() => of([] as JanelaAtendimento[])))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ agendamentos, disponibilidade, regioes, janelas }) => {
        this.agendamentos.set(agendamentos);
        const days = groupDisponibilidadeByDay(disponibilidade);
        this.disponibilidadeDia.set(days[0] ?? null);
        this.regioes.set(regioes);
        this.janelas.set(janelas);
      });
  }

  openReschedule(ag: AgendamentoEntrega): void {
    this.rescheduleTarget.set(ag);
    this.reagendarData = (ag.dataAgendada ?? this.baseDate).slice(0, 10);
    this.reagendarJanelaId = ag.janelaId ?? null;
    this.reagendarRegiaoId = ag.regiaoId ?? null;
    this.reagendarMotivo = '';
  }

  confirmReschedule(): void {
    const target = this.rescheduleTarget();
    const id = target?.id;
    if (!id || !this.reagendarData || !this.reagendarMotivo.trim()) {
      this.toast.warning('Informe a nova data e o motivo do reagendamento.');
      return;
    }
    this.mutating.set(true);
    this.api
      .reagendarAgendamento(id, {
        novaDataAgendada: this.reagendarData,
        novaJanelaId: this.reagendarJanelaId,
        novaRegiaoId: this.reagendarRegiaoId,
        motivo: this.reagendarMotivo.trim()
      })
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível reagendar.').message);
          return of(null);
        }),
        finalize(() => this.mutating.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.toast.success('Entrega reagendada com sucesso.');
        this.rescheduleTarget.set(null);
        this.loadAll();
      });
  }

  async cancelSchedule(ag: AgendamentoEntrega): Promise<void> {
    const id = ag.id;
    if (!id) return;
    const motivo = await this.dialog.prompt({
      title: `Cancelar agendamento #${id}?`,
      message: `Destinatário: ${this.recipientLabel(ag)}. O saldo voltará a ficar disponível para novo agendamento.`,
      label: 'Motivo do cancelamento',
      placeholder: 'Informe o motivo...',
      required: true,
      requiredMessage: 'Motivo obrigatório.',
      confirmLabel: 'Cancelar agendamento',
      cancelLabel: 'Voltar',
      tone: 'danger'
    });
    if (!motivo) return;
    this.mutating.set(true);
    this.api
      .cancelarAgendamento(id, { motivo })
      .pipe(
        catchError((err) => {
          this.toast.danger(parseApiError(err, 'Não foi possível cancelar o agendamento.').message);
          return of(null);
        }),
        finalize(() => this.mutating.set(false))
      )
      .subscribe((res) => {
        if (!res) return;
        this.toast.success('Agendamento cancelado.');
        this.loadAll();
      });
  }

  goToPendingOrders(): void {
    void this.router.navigate(['/logistics/pending-orders']);
  }

  private groupByDate(items: AgendamentoEntrega[]): Map<string, AgendamentoEntrega[]> {
    const map = new Map<string, AgendamentoEntrega[]>();
    for (const item of items) {
      const key = (item.dataAgendada ?? '').slice(0, 10);
      if (!key) continue;
      const list = map.get(key) ?? [];
      list.push(item);
      map.set(key, list);
    }
    return map;
  }

  private startOfWeekIso(isoDate: string): string {
    const d = new Date(`${isoDate}T12:00:00Z`);
    const day = d.getUTCDay();
    const diff = day === 0 ? -6 : 1 - day;
    d.setUTCDate(d.getUTCDate() + diff);
    return d.toISOString().slice(0, 10);
  }
}
