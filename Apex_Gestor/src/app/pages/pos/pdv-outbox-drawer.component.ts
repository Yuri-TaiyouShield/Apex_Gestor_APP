import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

import { formatDateTimeBr } from '../../core/formatters';
import { OFFLINE_OPERATION_POLICY } from '../../core/offline/offline.models';
import { SyncOutboxService } from '../../core/offline/sync-outbox.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';

@Component({
  selector: 'app-pdv-outbox-drawer',
  standalone: true,
  imports: [CommonModule, IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="outbox-drawer" aria-label="Fila de sincronização offline">
      <div class="outbox-head">
        <div class="outbox-title">
          <span class="conn-pill" [class.is-offline]="!outbox.isOnline()">
            <ion-icon [name]="outbox.isOnline() ? 'checkmark-circle-outline' : 'cloud-offline-outline'" aria-hidden="true"></ion-icon>
            {{ outbox.isOnline() ? 'Online' : 'Offline · Fila Local' }}
          </span>
          <strong>Outbox Offline</strong>
          <small>
            Pendentes: {{ outbox.pendingCount() }}
            · Conflitos: {{ outbox.conflictCount() }}
            · Falhas: {{ outbox.failedCount() }}
          </small>
        </div>

        <div class="outbox-actions">
          <ion-button
            size="small"
            fill="outline"
            [disabled]="outbox.syncing() || !outbox.isOnline() || outbox.pendingCount() === 0"
            (click)="syncNow()"
          >
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            {{ outbox.syncing() ? 'Sincronizando...' : 'Sincronizar agora' }}
          </ion-button>
          <ion-button size="small" fill="clear" (click)="showPolicy.set(!showPolicy())">
            {{ showPolicy() ? 'Ocultar matriz legal' : 'Matriz Offline/Fiscal' }}
          </ion-button>
          <ion-button size="small" fill="clear" (click)="expanded.set(!expanded())">
            {{ expanded() ? 'Recolher' : 'Ver fila (' + outbox.outboxItems().length + ')' }}
          </ion-button>
        </div>
      </div>

      @if (showPolicy()) {
        <div class="policy-grid" role="region" aria-label="Classificação legal de operações offline">
          @for (rule of policyRules; track rule.operationType) {
            <div class="policy-card">
              <span class="cap-badge" [class.is-online-only]="rule.capability === 'ONLINE_ONLY'" [class.is-conditional]="rule.capability === 'CONTINGENCY_CONDITIONAL'">
                {{ rule.capability }}
              </span>
              <strong>{{ rule.operationType }}</strong>
              <small>{{ rule.description }}</small>
            </div>
          }
        </div>
      }

      @if (expanded() || outbox.conflictCount() > 0) {
        <div class="outbox-list">
          @for (item of outbox.outboxItems(); track item.id) {
            <article class="outbox-item" [class.is-conflict]="item.status === 'CONFLICT'" [class.is-failed]="item.status === 'FAILED'">
              <div class="outbox-item-main">
                <div class="outbox-item-meta">
                  <span class="status-tag">{{ item.status }}</span>
                  <strong>{{ item.operationType }}</strong>
                  @if (item.fiscalMode) {
                    <span class="mode-tag">{{ item.fiscalMode }}</span>
                  }
                  <small>Chave: {{ item.idempotencyKey.slice(0, 8) }}… · Tentativas: {{ item.attempts }}</small>
                </div>
                @if (item.receiptCode || item.numeroVenda) {
                  <small class="receipt-ok">Recibo {{ item.receiptCode }} · {{ item.numeroVenda || ('Venda #' + item.vendaId) }}</small>
                }
                @if (item.lastError) {
                  <p class="error-text">
                    @if (item.conflictCode) { [{{ item.conflictCode }}] } {{ item.lastError }}
                  </p>
                }
              </div>

              <div class="outbox-item-actions">
                @if (item.status === 'CONFLICT' || item.status === 'FAILED') {
                  <ion-button size="small" fill="outline" [disabled]="!outbox.isOnline()" (click)="retryItem(item.id)">
                    Tentar novamente
                  </ion-button>
                  <ion-button size="small" fill="outline" color="danger" (click)="discardItem(item.id)">
                    Descartar
                  </ion-button>
                }
              </div>
            </article>
          } @empty {
            <p class="empty-note">Nenhuma operação na fila local para esta filial.</p>
          }

          @if (outbox.syncHistory().length > 0) {
            <details class="history-box">
              <summary>Histórico recente de sincronização ({{ outbox.syncHistory().length }})</summary>
              <ul>
                @for (hist of outbox.syncHistory().slice(0, 10); track hist.id) {
                  <li>
                    <strong>{{ hist.status }}</strong> · {{ hist.operationType }} · {{ formatDate(hist.syncedAt) }} — {{ hist.message }}
                  </li>
                }
              </ul>
            </details>
          }
        </div>
      }
    </section>
  `,
  styles: [`
    .outbox-drawer { border: 1px solid var(--apex-border); border-radius: 12px; background: var(--apex-bg-surface); padding: 10px 14px; display: grid; gap: 10px; margin-bottom: 14px; }
    .outbox-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 10px; }
    .outbox-title { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .outbox-title small { color: var(--apex-text-muted); font-size: 0.8rem; }
    .outbox-actions { display: flex; flex-wrap: wrap; gap: 6px; }
    .conn-pill { display: inline-flex; align-items: center; gap: 4px; border-radius: 999px; padding: 3px 10px; font-size: 0.76rem; font-weight: 700; background: rgba(16, 185, 129, 0.14); color: #047857; }
    .conn-pill.is-offline { background: rgba(245, 158, 11, 0.18); color: #b45309; }
    .policy-grid { display: grid; gap: 8px; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); }
    .policy-card { border: 1px solid var(--apex-border); border-radius: 8px; padding: 8px; display: grid; gap: 4px; font-size: 0.78rem; }
    .cap-badge { font-size: 0.68rem; font-weight: 700; padding: 2px 6px; border-radius: 6px; width: fit-content; background: rgba(16, 185, 129, 0.15); color: #047857; }
    .cap-badge.is-conditional { background: rgba(245, 158, 11, 0.16); color: #b45309; }
    .cap-badge.is-online-only { background: rgba(220, 38, 38, 0.14); color: #b91c1c; }
    .outbox-list { display: grid; gap: 8px; }
    .outbox-item { border: 1px solid var(--apex-border); border-radius: 8px; padding: 8px 10px; display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 8px; }
    .outbox-item.is-conflict { border-color: #dc2626; background: rgba(220, 38, 38, 0.05); }
    .outbox-item.is-failed { border-color: #d97706; background: rgba(245, 158, 11, 0.05); }
    .outbox-item-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; font-size: 0.82rem; }
    .status-tag, .mode-tag { font-size: 0.7rem; font-weight: 700; padding: 2px 6px; border-radius: 6px; background: var(--apex-bg-input); border: 1px solid var(--apex-border); }
    .receipt-ok { color: #047857; display: block; font-size: 0.78rem; }
    .error-text { color: #b91c1c; margin: 4px 0 0; font-size: 0.78rem; }
    .outbox-item-actions { display: flex; gap: 6px; }
    .empty-note { margin: 0; color: var(--apex-text-muted); font-size: 0.82rem; }
    .history-box summary { cursor: pointer; font-size: 0.8rem; color: var(--apex-text-muted); }
    .history-box ul { margin: 6px 0 0; padding-left: 18px; font-size: 0.76rem; color: var(--apex-text-muted); }
  `]
})
export class PdvOutboxDrawerComponent {
  readonly outbox = inject(SyncOutboxService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);

  readonly expanded = signal(false);
  readonly showPolicy = signal(false);
  readonly policyRules = OFFLINE_OPERATION_POLICY;
  readonly formatDate = formatDateTimeBr;

  async syncNow(): Promise<void> {
    const receipts = await this.outbox.flushQueue();
    if (receipts.length > 0) {
      this.toast.success(`${receipts.length} operação(ões) processada(s) na sincronização.`);
    }
  }

  async retryItem(id: string): Promise<void> {
    await this.outbox.resolveConflict(id, 'RETRY', 'Reenvio solicitado pelo operador');
  }

  async discardItem(id: string): Promise<void> {
    const reason = await this.dialog.prompt({
      title: 'Descartar operação offline em conflito?',
      message: 'Informe o motivo auditável para descartar esta operação da fila local.',
      label: 'Motivo obrigatório',
      placeholder: 'Ex.: venda refeita no caixa ou estoque ajustado',
      required: true,
      tone: 'danger',
      confirmLabel: 'Descartar',
      cancelLabel: 'Manter'
    });
    if (!reason) {
      return;
    }
    await this.outbox.resolveConflict(id, 'DISCARD', reason);
    this.toast.success('Operação descartada com registro auditado.');
  }
}
