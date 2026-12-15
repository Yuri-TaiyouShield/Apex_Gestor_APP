import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { IonIcon } from '@ionic/angular/standalone';

@Component({
  selector: 'apex-error-summary',
  standalone: true,
  imports: [IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (visible()) {
      <div class="error-summary" role="alert" aria-live="assertive">
        <ion-icon name="alert-circle-outline" class="error-icon" aria-hidden="true"></ion-icon>
        <div class="error-body">
          <strong>{{ title() }}</strong>
          @if (message()) {
            <p>{{ message() }}</p>
          }
          @if (errors().length > 0) {
            <ul>
              @for (item of errors(); track $index) {
                <li>{{ item }}</li>
              }
            </ul>
          }
          @if (traceId()) {
            <span class="trace-tag">Rastreio: {{ traceId() }}</span>
          }
        </div>
      </div>
    }
  `,
  styles: [`
    :host {
      display: block;
    }

    .error-summary {
      align-items: flex-start;
      background: var(--apex-status-danger-bg);
      border: 1px solid var(--apex-status-danger-border);
      border-radius: var(--apex-radius-md);
      color: var(--apex-text-primary);
      display: flex;
      gap: 12px;
      padding: 12px 16px;
    }

    .error-icon {
      color: var(--apex-status-danger);
      flex: 0 0 auto;
      font-size: 1.3rem;
      margin-top: 2px;
    }

    .error-body {
      display: grid;
      gap: 4px;
      min-width: 0;
    }

    .error-body strong {
      color: var(--apex-status-danger);
      font-size: var(--apex-font-size-sm);
    }

    .error-body p {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-xs);
      margin: 0;
    }

    .error-body ul {
      color: var(--apex-text-secondary);
      font-size: var(--apex-font-size-xs);
      margin: 2px 0 0;
      padding-left: 18px;
    }

    .trace-tag {
      color: var(--apex-text-muted);
      font-family: var(--apex-font-mono);
      font-size: var(--apex-font-size-2xs);
      margin-top: 2px;
    }
  `]
})
export class ApexErrorSummaryComponent {
  readonly title = input('Revise os dados informados');
  readonly message = input('');
  readonly errors = input<string[]>([]);
  readonly traceId = input<string | undefined>(undefined);

  readonly visible = computed(() => Boolean(this.message().trim()) || this.errors().length > 0);
}
