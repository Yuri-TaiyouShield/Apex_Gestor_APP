import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

@Component({
  selector: 'apex-form-actions',
  standalone: true,
  imports: [IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <footer class="form-actions toolbar-card">
      <div class="actions-start">
        <ion-button
          type="button"
          fill="outline"
          [disabled]="loading()"
          (click)="cancelled.emit()"
        >
          <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
          {{ cancelLabel() }}
        </ion-button>
      </div>

      <div class="actions-end">
        @if (saveAndContinueLabel()) {
          <ion-button
            type="button"
            fill="outline"
            [disabled]="loading() || disabled()"
            (click)="saveAndContinue.emit()"
          >
            {{ saveAndContinueLabel() }}
          </ion-button>
        }

        <ion-button
          type="button"
          class="apex-btn-gradient"
          [disabled]="loading() || disabled()"
          (click)="submitted.emit()"
        >
          <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
          {{ loading() ? savingLabel() : submitLabel() }}
        </ion-button>
      </div>
    </footer>
  `,
  styles: [`
    :host {
      display: block;
    }

    .form-actions {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      justify-content: space-between;
      padding: 14px 18px;
    }

    .actions-start,
    .actions-end {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 10px;
    }

    @media (max-width: 640px) {
      .form-actions {
        align-items: stretch;
        flex-direction: column-reverse;
      }

      .actions-start,
      .actions-end {
        flex-direction: column-reverse;
        width: 100%;
      }

      .form-actions ion-button {
        width: 100%;
      }
    }
  `]
})
export class ApexFormActionsComponent {
  readonly submitLabel = input('Salvar');
  readonly savingLabel = input('Salvando...');
  readonly cancelLabel = input('Cancelar');
  readonly saveAndContinueLabel = input<string | null>(null);
  readonly loading = input(false);
  readonly disabled = input(false);

  readonly submitted = output<void>();
  readonly saveAndContinue = output<void>();
  readonly cancelled = output<void>();
}
