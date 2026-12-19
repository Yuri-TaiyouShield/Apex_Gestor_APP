import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'apex-form-section',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="form-section toolbar-card">
      <header class="section-header">
        @if (step() !== null) {
          <span class="section-step">{{ step() }}</span>
        }
        <div class="section-heading">
          <h2>{{ title() }}</h2>
          @if (description()) {
            <p>{{ description() }}</p>
          }
        </div>
      </header>
      <div class="section-grid" [attr.data-columns]="columns()">
        <ng-content></ng-content>
      </div>
    </section>
  `,
  styles: [`
    :host {
      display: block;
    }

    .form-section {
      padding: var(--apex-card-pad, 20px);
    }

    .section-header {
      align-items: flex-start;
      border-bottom: 1px solid var(--apex-border-subtle);
      display: flex;
      gap: 12px;
      margin-bottom: 16px;
      padding-bottom: 12px;
    }

    .section-step {
      align-items: center;
      background: var(--apex-primary-soft);
      border: 1px solid color-mix(in srgb, var(--apex-brand-primary) 26%, transparent);
      border-radius: var(--apex-radius-md);
      color: var(--apex-text-brand);
      display: inline-flex;
      flex: 0 0 auto;
      font-size: var(--apex-font-size-xs);
      font-weight: 800;
      height: 28px;
      justify-content: center;
      min-width: 28px;
      padding: 0 8px;
    }

    .section-heading h2 {
      color: var(--apex-text-primary);
      font-size: 1rem;
      font-weight: 750;
      letter-spacing: -0.01em;
      margin: 0;
    }

    .section-heading p {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      margin: 4px 0 0;
    }

    .section-grid {
      display: grid;
      gap: 14px 16px;
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .section-grid[data-columns="1"] {
      grid-template-columns: minmax(0, 1fr);
    }

    .section-grid[data-columns="3"] {
      grid-template-columns: repeat(3, minmax(0, 1fr));
    }

    @media (max-width: 820px) {
      .section-grid,
      .section-grid[data-columns="3"] {
        grid-template-columns: minmax(0, 1fr);
      }
    }
  `]
})
export class ApexFormSectionComponent {
  readonly title = input.required<string>();
  readonly description = input('');
  readonly step = input<string | number | null>(null);
  readonly columns = input<1 | 2 | 3>(2);
}
