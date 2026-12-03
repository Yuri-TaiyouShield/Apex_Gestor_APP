import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-apex-logo',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg
      class="apex-logo-svg"
      xmlns="http://www.w3.org/2000/svg"
      viewBox="50 40 405 460"
      width="42"
      height="42"
      fill="none"
      [attr.role]="decorative() ? null : 'img'"
      [attr.aria-hidden]="decorative() ? 'true' : null"
      [attr.aria-label]="decorative() ? null : ariaLabel()"
    >
      <!-- Anéis Concêntricos -->
      <circle
        class="apex-logo-ring-outer"
        cx="252"
        cy="296"
        r="185"
        stroke="var(--apex-logo-ink, currentColor)"
        stroke-width="3.6"
      />
      <circle
        class="apex-logo-ring-inner"
        cx="252"
        cy="296"
        r="161"
        stroke="var(--apex-logo-ink, currentColor)"
        stroke-width="14.5"
      />

      <!-- Esferas Orbitais (5 bolas) -->
      <circle class="apex-logo-orb" cx="260.5" cy="126.5" r="50.5" fill="var(--apex-logo-ink, currentColor)" />
      <circle class="apex-logo-orb" cx="325.2" cy="63" r="12.2" fill="var(--apex-logo-ink, currentColor)" />
      <circle class="apex-logo-orb" cx="397" cy="401" r="39" fill="var(--apex-logo-ink, currentColor)" />
      <circle class="apex-logo-orb" cx="123" cy="386" r="23" fill="var(--apex-logo-ink, currentColor)" />
      <circle class="apex-logo-orb" cx="104" cy="447" r="11.8" fill="var(--apex-logo-ink, currentColor)" />

      <!-- Letra A Estilizada (Sem barra horizontal, com dois cortes diagonais e faixa laranja) -->
      <polygon
        class="apex-logo-letter"
        points="240,211 263.5,211 265.3,217.2 221.6,261.2"
        fill="var(--apex-logo-ink, currentColor)"
      />
      <polygon
        class="apex-logo-letter"
        points="267.3,223.8 270.3,230.8 214,286.2 217,276"
        fill="var(--apex-logo-ink, currentColor)"
      />
      <polygon
        class="apex-logo-accent"
        points="249.5,259.6 249.5,266.8 207.8,306 210.8,296.5"
        fill="var(--apex-logo-accent, #F2911B)"
      />
      <polygon
        class="apex-logo-accent"
        points="272.5,237.8 274.8,243.5 253.8,262.8 253.8,255.8"
        fill="var(--apex-logo-accent, #F2911B)"
      />
      <polygon
        class="apex-logo-letter"
        points="243.2,280.2 221.2,355 191,355 204.5,317.8"
        fill="var(--apex-logo-ink, currentColor)"
      />
      <polygon
        class="apex-logo-letter"
        points="274.8,243.5 311,355 282,355 253.8,262.8"
        fill="var(--apex-logo-ink, currentColor)"
      />
    </svg>
  `,
  styles: [`
    :host {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      line-height: 0;
      width: 42px;
      height: 42px;
    }

    .apex-logo-svg {
      display: block;
      width: 100%;
      height: 100%;
      overflow: visible;
    }
  `]
})
export class ApexLogoComponent {
  readonly decorative = input(true);
  readonly ariaLabel = input('Logotipo Apex Gestor');
}
