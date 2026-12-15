import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

import { formatDateTimeBr } from '../../../core/formatters';
import {
  EtapaHistoricoLogistico,
  HistoricoEventoResponse,
  OrigemEventoLogistico
} from '../../../core/models/logistics.models';
import { ApexEmptyStateComponent } from '../empty-state/apex-empty-state.component';
import { ApexBadgeTone, ApexStatusBadgeComponent } from '../status-badge/apex-status-badge.component';

const ETAPA_LABELS: Record<EtapaHistoricoLogistico, string> = {
  PEDIDO_APROVADO: 'Pedido Aprovado',
  ENTREGA_AGENDADA: 'Entrega Agendada',
  AGUARDANDO_SEPARACAO: 'Aguardando Separação',
  EM_SEPARACAO: 'Em Separação',
  SEPARACAO_CONCLUIDA: 'Separação Concluída',
  CONFERENCIA_CONCLUIDA: 'Conferência Concluída',
  ORDEM_EMITIDA: 'Ordem Emitida',
  AGUARDANDO_CARREGAMENTO: 'Aguardando Carregamento',
  CARREGAMENTO_CONCLUIDO: 'Carregamento Concluído',
  EM_TRANSPORTE: 'Em Transporte',
  CHEGADA_DESTINO: 'Chegada ao Destino',
  ENTREGA_PARCIAL: 'Entrega Parcial',
  ENTREGA_CONCLUIDA: 'Entrega Concluída',
  ENTREGA_NAO_REALIZADA: 'Entrega Não Realizada',
  EM_RETORNO: 'Em Retorno',
  REAGENDADA: 'Reagendada',
  CANCELADA: 'Cancelada'
};

const ETAPA_TONES: Record<EtapaHistoricoLogistico, ApexBadgeTone> = {
  PEDIDO_APROVADO: 'info',
  ENTREGA_AGENDADA: 'info',
  AGUARDANDO_SEPARACAO: 'neutral',
  EM_SEPARACAO: 'warning',
  SEPARACAO_CONCLUIDA: 'success',
  CONFERENCIA_CONCLUIDA: 'success',
  ORDEM_EMITIDA: 'info',
  AGUARDANDO_CARREGAMENTO: 'warning',
  CARREGAMENTO_CONCLUIDO: 'success',
  EM_TRANSPORTE: 'info',
  CHEGADA_DESTINO: 'info',
  ENTREGA_PARCIAL: 'warning',
  ENTREGA_CONCLUIDA: 'success',
  ENTREGA_NAO_REALIZADA: 'danger',
  EM_RETORNO: 'warning',
  REAGENDADA: 'warning',
  CANCELADA: 'danger'
};

const ORIGEM_LABELS: Record<OrigemEventoLogistico, string> = {
  WEB: 'Web',
  MOBILE_MOTORISTA: 'Mobile Motorista',
  SISTEMA: 'Sistema'
};

const MILESTONE_FLOW: ReadonlyArray<{ etapa: EtapaHistoricoLogistico; short: string }> = [
  { etapa: 'PEDIDO_APROVADO', short: 'Pedido' },
  { etapa: 'ENTREGA_AGENDADA', short: 'Agenda' },
  { etapa: 'SEPARACAO_CONCLUIDA', short: 'Separação' },
  { etapa: 'CONFERENCIA_CONCLUIDA', short: 'Conferência' },
  { etapa: 'ORDEM_EMITIDA', short: 'Ordem' },
  { etapa: 'CARREGAMENTO_CONCLUIDO', short: 'Carregada' },
  { etapa: 'EM_TRANSPORTE', short: 'Em Rota' },
  { etapa: 'CHEGADA_DESTINO', short: 'Chegada' },
  { etapa: 'ENTREGA_CONCLUIDA', short: 'Entregue' }
];

@Component({
  selector: 'apex-delivery-timeline',
  standalone: true,
  imports: [DecimalPipe, IonIcon, ApexEmptyStateComponent, ApexStatusBadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tl-container">
      @if (showMilestones() && events().length > 0) {
        <ol class="tl-milestones" aria-label="Etapas principais da entrega">
          @for (step of milestoneSteps(); track step.etapa) {
            <li class="tl-milestone" [class.is-done]="step.reached" [class.is-current]="step.isLatest">
              <span class="tl-milestone-dot" aria-hidden="true"></span>
              <span class="tl-milestone-label">{{ step.short }}</span>
            </li>
          }
        </ol>
      }

      @if (orderedEvents().length === 0) {
        <apex-empty-state
          icon="time-outline"
          [title]="emptyTitle()"
          [description]="emptyDescription()"
        />
      } @else {
        <ol class="tl-list" aria-label="Linha do tempo cronológica de eventos da entrega">
          @for (ev of orderedEvents(); track ev.id) {
            <li class="tl-item">
              <div class="tl-rail" aria-hidden="true">
                <span class="tl-dot" [attr.data-tone]="toneFor(ev.etapa)"></span>
                <span class="tl-line"></span>
              </div>
              <article class="tl-card">
                <div class="tl-head">
                  <div class="tl-head-left">
                    <strong class="tl-stage">{{ labelFor(ev.etapa) }}</strong>
                    <apex-status-badge [tone]="toneFor(ev.etapa)">
                      {{ origemLabel(ev.origem) }}
                    </apex-status-badge>
                  </div>
                  <time class="tl-time" [attr.datetime]="ev.ocorridoEm">
                    <ion-icon name="time-outline" aria-hidden="true"></ion-icon>
                    {{ formatDateTimeBr(ev.ocorridoEm) }}
                  </time>
                </div>

                @if (ev.statusAnterior || ev.statusNovo) {
                  <p class="tl-transition">
                    @if (ev.statusAnterior) {
                      <span>{{ ev.statusAnterior }}</span>
                      <span aria-hidden="true">→</span>
                    }
                    @if (ev.statusNovo) {
                      <strong>{{ ev.statusNovo }}</strong>
                    }
                  </p>
                }

                @if (ev.descricao) {
                  <p class="tl-desc">{{ ev.descricao }}</p>
                }

                <div class="tl-meta">
                  <span class="tl-meta-item">
                    <ion-icon name="person-circle-outline" aria-hidden="true"></ion-icon>
                    {{ actorLabel(ev) }}
                  </span>

                  @if (hasCoords(ev)) {
                    <span class="tl-meta-item">
                      <ion-icon name="location-outline" aria-hidden="true"></ion-icon>
                      {{ ev.latitude | number: '1.5-5' }}, {{ ev.longitude | number: '1.5-5' }}
                      @if (ev.precisaoM !== null && ev.precisaoM !== undefined) {
                        (±{{ ev.precisaoM | number: '1.0-0' }} m)
                      }
                    </span>
                  }

                  @if (ev.capturedAtClient) {
                    <span class="tl-meta-item">
                      <ion-icon name="compass-outline" aria-hidden="true"></ion-icon>
                      Capturado no dispositivo: {{ formatDateTimeBr(ev.capturedAtClient) }}
                    </span>
                  }
                </div>
              </article>
            </li>
          }
        </ol>
      }
    </div>
  `,
  styles: [`
    .tl-container {
      display: grid;
      gap: 14px;
    }

    .tl-milestones {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: flex;
      flex-wrap: wrap;
      gap: 8px 14px;
      list-style: none;
      margin: 0;
      padding: 10px 12px;
    }

    .tl-milestone {
      align-items: center;
      color: var(--apex-text-muted);
      display: inline-flex;
      font-size: var(--apex-font-size-2xs);
      font-weight: 600;
      gap: 6px;
    }

    .tl-milestone-dot {
      background: var(--apex-border-strong);
      border-radius: 999px;
      height: 8px;
      width: 8px;
    }

    .tl-milestone.is-done {
      color: var(--apex-text-primary);
    }

    .tl-milestone.is-done .tl-milestone-dot {
      background: var(--apex-status-success);
    }

    .tl-milestone.is-current .tl-milestone-dot {
      background: var(--apex-brand-primary);
      box-shadow: 0 0 0 3px var(--apex-primary-soft);
    }

    .tl-list {
      display: grid;
      gap: 0;
      list-style: none;
      margin: 0;
      padding: 0;
    }

    .tl-item {
      display: grid;
      gap: 12px;
      grid-template-columns: 18px minmax(0, 1fr);
    }

    .tl-rail {
      align-items: center;
      display: flex;
      flex-direction: column;
      padding-top: 4px;
    }

    .tl-dot {
      background: var(--apex-brand-primary);
      border: 2px solid var(--apex-bg-surface);
      border-radius: 999px;
      box-shadow: 0 0 0 2px var(--apex-border-default);
      flex-shrink: 0;
      height: 12px;
      width: 12px;
    }

    .tl-dot[data-tone='success'] {
      background: var(--apex-status-success);
    }

    .tl-dot[data-tone='warning'] {
      background: var(--apex-status-warning);
    }

    .tl-dot[data-tone='danger'] {
      background: var(--apex-status-danger);
    }

    .tl-dot[data-tone='info'] {
      background: var(--apex-brand-primary);
    }

    .tl-dot[data-tone='neutral'] {
      background: var(--apex-text-muted);
    }

    .tl-line {
      background: var(--apex-border-default);
      flex: 1;
      margin: 4px 0;
      min-height: 16px;
      width: 2px;
    }

    .tl-item:last-child .tl-line {
      display: none;
    }

    .tl-card {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 6px;
      margin-bottom: 10px;
      padding: 10px 12px;
    }

    .tl-head {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      justify-content: space-between;
    }

    .tl-head-left {
      align-items: center;
      display: inline-flex;
      flex-wrap: wrap;
      gap: 8px;
    }

    .tl-stage {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
      font-weight: 700;
    }

    .tl-time {
      align-items: center;
      color: var(--apex-text-muted);
      display: inline-flex;
      font-size: var(--apex-font-size-2xs);
      gap: 4px;
    }

    .tl-transition {
      color: var(--apex-text-secondary);
      display: inline-flex;
      flex-wrap: wrap;
      font-size: var(--apex-font-size-2xs);
      gap: 6px;
      margin: 0;
    }

    .tl-desc {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-xs);
      line-height: 1.45;
      margin: 0;
    }

    .tl-meta {
      color: var(--apex-text-muted);
      display: flex;
      flex-wrap: wrap;
      font-size: var(--apex-font-size-2xs);
      gap: 6px 14px;
    }

    .tl-meta-item {
      align-items: center;
      display: inline-flex;
      gap: 4px;
    }
  `]
})
export class ApexDeliveryTimelineComponent {
  readonly events = input<readonly HistoricoEventoResponse[]>([]);
  readonly reverseOrder = input(false);
  readonly showMilestones = input(true);
  readonly emptyTitle = input('Nenhum evento cronológico');
  readonly emptyDescription = input('Os eventos de rastreio aparecerão aqui conforme a entrega avançar.');

  readonly formatDateTimeBr = formatDateTimeBr;

  readonly orderedEvents = computed(() => {
    const list = [...(this.events() ?? [])].sort((a, b) =>
      (a.ocorridoEm || '').localeCompare(b.ocorridoEm || '') || a.id - b.id
    );
    return this.reverseOrder() ? list.reverse() : list;
  });

  readonly milestoneSteps = computed(() => {
    const all = this.events() ?? [];
    const seen = new Set(all.map((e) => e.etapa));
    const latest = all.length > 0 ? all[all.length - 1].etapa : null;
    return MILESTONE_FLOW.map((step) => ({
      ...step,
      reached: seen.has(step.etapa),
      isLatest: latest === step.etapa
    }));
  });

  labelFor(etapa: EtapaHistoricoLogistico): string {
    return ETAPA_LABELS[etapa] ?? etapa;
  }

  toneFor(etapa: EtapaHistoricoLogistico): ApexBadgeTone {
    return ETAPA_TONES[etapa] ?? 'neutral';
  }

  origemLabel(origem: OrigemEventoLogistico): string {
    return ORIGEM_LABELS[origem] ?? origem;
  }

  actorLabel(ev: HistoricoEventoResponse): string {
    if (ev.atorNome && ev.atorNome.trim()) {
      return ev.atorNome.trim();
    }
    if (ev.atorUsuarioId != null) {
      return `Usuário #${ev.atorUsuarioId}`;
    }
    return 'Sistema';
  }

  hasCoords(ev: HistoricoEventoResponse): boolean {
    return ev.latitude != null && ev.longitude != null;
  }
}
