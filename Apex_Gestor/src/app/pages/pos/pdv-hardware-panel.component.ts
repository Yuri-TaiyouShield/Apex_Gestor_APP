import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonButton, IonIcon, IonSelect, IonSelectOption } from '@ionic/angular/standalone';

import { HardwareManagerService } from '../../core/hardware/hardware-manager.service';
import { ScaleProtocol } from '../../core/hardware/hardware.ports';
import { ToastService } from '../../core/ui/toast.service';

@Component({
  selector: 'app-pdv-hardware-panel',
  standalone: true,
  imports: [CommonModule, FormsModule, IonButton, IonIcon, IonSelect, IonSelectOption],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="hw-panel" aria-label="Diagnóstico de periféricos PDV">
      <div class="hw-head">
        <div class="hw-title">
          <strong>Periféricos &amp; Hardware</strong>
          <span class="hw-mode-pill" [class.is-sim]="hw.activeMode() === 'simulation'">
            Modo: {{ hw.activeMode() === 'simulation' ? 'Simulador Seguro' : hw.activeMode() }}
          </span>
        </div>
        <div class="hw-actions">
          <ion-button size="small" fill="outline" (click)="probe()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Sondar
          </ion-button>
          <ion-button size="small" fill="outline" (click)="openDrawer()">
            <ion-icon slot="start" name="cash-outline" aria-hidden="true"></ion-icon>
            Gaveta (F9)
          </ion-button>
          <ion-button size="small" fill="outline" [disabled]="!hw.lastPrintedDoc()" (click)="reprint()">
            <ion-icon slot="start" name="receipt-outline" aria-hidden="true"></ion-icon>
            Reimprimir (F10)
          </ion-button>
          <ion-button size="small" fill="clear" (click)="expanded.set(!expanded())">
            {{ expanded() ? 'Ocultar painel' : 'Diagnóstico' }}
          </ion-button>
        </div>
      </div>

      @if (hw.lastError()) {
        <div class="hw-error" role="alert">
          <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
          <span>{{ hw.lastError() }}</span>
          <ion-button size="small" fill="clear" (click)="recover()">Recuperar conexão</ion-button>
        </div>
      }

      @if (expanded()) {
        <div class="hw-grid">
          @for (dev of hw.devices(); track dev.device) {
            <div class="hw-card" [class.is-sim]="dev.simulated" [class.is-disconnected]="dev.state === 'disconnected' || dev.state === 'error'">
              <div class="hw-card-head">
                <strong>{{ dev.label }}</strong>
                <span class="hw-state">{{ dev.simulated ? 'SIMULADO' : dev.state.toUpperCase() }}</span>
              </div>
              <small>{{ dev.detail }}</small>
            </div>
          }
        </div>

        <div class="hw-tools">
          <div class="scale-row">
            <ion-select label="Protocolo Balança" label-placement="stacked" [(ngModel)]="scaleProtocol">
              <ion-select-option value="auto">Auto (Toledo/Filizola/Urano)</ion-select-option>
              <ion-select-option value="toledo">Toledo Prix</ion-select-option>
              <ion-select-option value="filizola">Filizola</ion-select-option>
              <ion-select-option value="urano">Urano</ion-select-option>
            </ion-select>
            <ion-button size="small" fill="outline" (click)="readScale()">Ler peso da balança</ion-button>
            @if (hw.supportsWebSerial()) {
              <ion-button size="small" fill="clear" (click)="connectPrinter()">Conectar Impressora USB/Serial</ion-button>
              <ion-button size="small" fill="clear" (click)="connectScale()">Conectar Balança Serial</ion-button>
            }
          </div>
          @if (lastWeightText()) {
            <p class="scale-readout">{{ lastWeightText() }}</p>
          }
          @if (hw.lastReceiptPreview()) {
            <pre class="receipt-preview" aria-label="Pré-visualização do último cupom ESC/POS">{{ hw.lastReceiptPreview() }}</pre>
          }
        </div>
      }
    </section>
  `,
  styles: [`
    .hw-panel { border: 1px solid var(--apex-border); border-radius: 12px; background: var(--apex-bg-surface); padding: 10px 14px; display: grid; gap: 10px; margin-bottom: 14px; }
    .hw-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 8px; }
    .hw-title { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
    .hw-mode-pill { font-size: 0.74rem; font-weight: 700; border-radius: 999px; padding: 2px 10px; background: rgba(16, 185, 129, 0.14); color: #047857; }
    .hw-mode-pill.is-sim { background: rgba(59, 130, 246, 0.14); color: #1d4ed8; }
    .hw-actions { display: flex; flex-wrap: wrap; gap: 6px; }
    .hw-error { display: flex; align-items: center; gap: 8px; font-size: 0.82rem; color: #b91c1c; background: rgba(220, 38, 38, 0.08); padding: 6px 10px; border-radius: 8px; }
    .hw-grid { display: grid; gap: 8px; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); }
    .hw-card { border: 1px solid var(--apex-border); border-radius: 8px; padding: 8px 10px; display: grid; gap: 4px; }
    .hw-card.is-sim { border-style: dashed; }
    .hw-card.is-disconnected { border-color: #d97706; }
    .hw-card-head { display: flex; justify-content: space-between; align-items: center; gap: 6px; font-size: 0.82rem; }
    .hw-state { font-size: 0.68rem; font-weight: 700; padding: 2px 6px; border-radius: 6px; background: var(--apex-bg-input); }
    .hw-card small { color: var(--apex-text-muted); font-size: 0.76rem; }
    .hw-tools { display: grid; gap: 8px; }
    .scale-row { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 8px; }
    .scale-row ion-select { max-width: 240px; }
    .scale-readout { margin: 0; font-size: 0.82rem; font-weight: 600; color: #047857; }
    .receipt-preview { margin: 0; padding: 10px; border-radius: 8px; background: var(--apex-bg-input); border: 1px solid var(--apex-border); font-size: 0.74rem; line-height: 1.35; max-height: 220px; overflow: auto; }
  `]
})
export class PdvHardwarePanelComponent {
  readonly hw = inject(HardwareManagerService);
  private readonly toast = inject(ToastService);

  @Output() readonly scaleWeightCaptured = new EventEmitter<number>();

  readonly expanded = signal(false);
  readonly lastWeightText = signal('');
  scaleProtocol: ScaleProtocol = 'auto';

  async probe(): Promise<void> {
    await this.hw.probeAll();
    this.toast.success('Sondagem de periféricos concluída.');
  }

  async recover(): Promise<void> {
    await this.hw.recoverConnections();
    this.toast.success('Conexões de hardware reinicializadas.');
  }

  async openDrawer(): Promise<void> {
    const res = await this.hw.openCashDrawer();
    this.toast.success(
      res.simulated ? `Gaveta acionada em modo simulador (ESC/POS ${res.commandHex}).` : 'Gaveta de dinheiro aberta.'
    );
  }

  async reprint(): Promise<void> {
    const res = await this.hw.reprintLastReceipt();
    if (res) {
      this.toast.success(res.simulated ? 'Recibo reimpresso (simulador ESC/POS).' : 'Recibo enviado para impressora.');
    }
  }

  async readScale(): Promise<void> {
    const res = await this.hw.readScaleWeight({ protocol: this.scaleProtocol });
    if (res.ok) {
      this.lastWeightText.set(
        `Peso lido (${res.protocol}${res.simulated ? ' · simulador' : ''}): ${res.weightKg.toFixed(3)} kg (${res.stable ? 'estável' : 'instável'})`
      );
      this.scaleWeightCaptured.emit(res.weightKg);
    } else {
      this.lastWeightText.set(`Falha na leitura (${res.error ?? 'erro desconhecido'}).`);
    }
  }

  async connectPrinter(): Promise<void> {
    try {
      await this.hw.enableWebSerialPrinter();
      this.toast.success('Impressora serial conectada.');
    } catch (err) {
      this.toast.danger(err instanceof Error ? err.message : 'Não foi possível conectar a impressora.');
    }
  }

  async connectScale(): Promise<void> {
    try {
      await this.hw.enableWebSerialScale();
      this.toast.success('Balança serial conectada.');
    } catch (err) {
      this.toast.danger(err instanceof Error ? err.message : 'Não foi possível conectar a balança.');
    }
  }
}
