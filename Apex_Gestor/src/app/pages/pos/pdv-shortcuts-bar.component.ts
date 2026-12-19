import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

import { PdvShortcutsService } from '../../core/pdv/pdv-shortcuts.service';

@Component({
  selector: 'app-pdv-shortcuts-bar',
  standalone: true,
  imports: [CommonModule, IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="shortcut-bar" aria-label="Atalhos de teclado do PDV">
      <div class="shortcut-chips">
        @for (item of shortcuts.definitions; track item.action) {
          <span class="shortcut-chip">
            <kbd>{{ item.keyLabel }}</kbd>
            <span>{{ shortLabel(item.action) }}</span>
          </span>
        }
      </div>
      <ion-button size="small" fill="clear" (click)="shortcuts.toggleHelp()">
        <ion-icon slot="start" name="alert-circle-outline" aria-hidden="true"></ion-icon>
        Ajuda (F1)
      </ion-button>
    </nav>

    @if (shortcuts.helpOpen()) {
      <div class="shortcut-backdrop" role="dialog" aria-modal="true" aria-labelledby="pdv-help-title">
        <div class="shortcut-modal">
          <header class="shortcut-modal-head">
            <div>
              <h2 id="pdv-help-title">Atalhos Profissionais de PDV &amp; Caixa</h2>
              <p>Atalhos seguros que preservam F5/F11/F12 e Ctrl+B do navegador.</p>
            </div>
            <ion-button size="small" fill="outline" (click)="shortcuts.closeHelp()">
              <ion-icon slot="icon-only" name="close-outline" aria-hidden="true"></ion-icon>
            </ion-button>
          </header>

          <table class="shortcut-table">
            <thead>
              <tr>
                <th>Tecla</th>
                <th>Contexto</th>
                <th>Ação</th>
              </tr>
            </thead>
            <tbody>
              @for (item of shortcuts.definitions; track item.action) {
                <tr>
                  <td><kbd>{{ item.keyLabel }}</kbd></td>
                  <td>{{ item.context }}</td>
                  <td>{{ item.description }}</td>
                </tr>
              }
            </tbody>
          </table>

          <p class="syntax-tip">
            <strong>Dica de leitura rápida (F2):</strong> digite <code>2.5*7891234567890</code> e pressione Enter para lançar 2,500 unidades/kg do item. Etiquetas de balança EAN-13 (<code>2CCCCCWWWWWD</code>) também são decodificadas automaticamente.
          </p>
        </div>
      </div>
    }
  `,
  styles: [`
    .shortcut-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; padding: 6px 12px; border: 1px solid var(--apex-border); border-radius: 10px; background: var(--apex-bg-surface); margin-bottom: 12px; font-size: 0.76rem; }
    .shortcut-chips { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .shortcut-chip { display: inline-flex; align-items: center; gap: 4px; color: var(--apex-text-muted); }
    kbd { background: var(--apex-bg-input); border: 1px solid var(--apex-border); border-radius: 4px; padding: 1px 5px; font-family: monospace; font-size: 0.74rem; color: var(--apex-text-primary); }
    .shortcut-backdrop { position: fixed; inset: 0; background: rgba(15, 23, 42, 0.55); display: grid; place-items: center; z-index: 9999; padding: 16px; }
    .shortcut-modal { background: var(--apex-bg-surface, #ffffff); border: 1px solid var(--apex-border); border-radius: 14px; max-width: 660px; width: 100%; padding: 18px; display: grid; gap: 12px; box-shadow: 0 20px 50px rgba(0, 0, 0, 0.25); }
    .shortcut-modal-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
    .shortcut-modal-head h2 { margin: 0; font-size: 1.05rem; }
    .shortcut-modal-head p { margin: 4px 0 0; font-size: 0.82rem; color: var(--apex-text-muted); }
    .shortcut-table { width: 100%; border-collapse: collapse; font-size: 0.84rem; }
    .shortcut-table th, .shortcut-table td { text-align: left; padding: 7px 8px; border-bottom: 1px solid var(--apex-border); }
    .syntax-tip { margin: 0; font-size: 0.8rem; color: var(--apex-text-muted); background: var(--apex-bg-input); padding: 8px 10px; border-radius: 8px; }
  `]
})
export class PdvShortcutsBarComponent {
  readonly shortcuts = inject(PdvShortcutsService);

  shortLabel(action: string): string {
    const map: Record<string, string> = {
      HELP: 'Ajuda',
      FOCUS_BARCODE: 'Código/Busca',
      SELECT_CLIENT: 'Cliente',
      EDIT_QTY: 'Qtd',
      APPLY_DISCOUNT: 'Desconto',
      PAYMENT_SPLIT: 'Pagamento',
      FINALIZE_SALE: 'Finalizar',
      CASHIER_DRAWER: 'Gaveta/Caixa',
      REPRINT_RECEIPT: 'Reimprimir',
      CANCEL_SALE: 'Cancelar'
    };
    return map[action] ?? action;
  }
}
