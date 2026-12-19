import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ApexLogoComponent } from './apex-logo.component';

describe('ApexLogoComponent', () => {
  let fixture: ComponentFixture<ApexLogoComponent>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ApexLogoComponent]
    });
    fixture = TestBed.createComponent(ApexLogoComponent);
  });

  it('renderiza o logotipo vetorial sem fundo com viewBox, 2 anéis concêntricos, 5 esferas orbitais e a letra A estilizada com variáveis CSS', () => {
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    const svg = host.querySelector('svg.apex-logo-svg');
    expect(svg).not.toBeNull();
    expect(svg?.getAttribute('viewBox')).toBe('50 40 405 460');
    expect(svg?.getAttribute('fill')).toBe('none');
    expect(svg?.getAttribute('aria-hidden')).toBe('true');
    expect(svg?.getAttribute('role')).toBeNull();
    expect(svg?.getAttribute('aria-label')).toBeNull();

    const rings = host.querySelectorAll('circle.apex-logo-ring-outer, circle.apex-logo-ring-inner');
    expect(rings.length).toBe(2);
    expect(rings[0]?.getAttribute('stroke')).toBe('var(--apex-logo-ink, currentColor)');

    const orbs = host.querySelectorAll('circle.apex-logo-orb');
    expect(orbs.length).toBe(5);
    expect(orbs[0]?.getAttribute('fill')).toBe('var(--apex-logo-ink, currentColor)');

    const accentPolygons = host.querySelectorAll('polygon.apex-logo-accent');
    expect(accentPolygons.length).toBe(2);
    expect(accentPolygons[0]?.getAttribute('fill')).toBe('var(--apex-logo-accent, #F2911B)');

    const letterPolygons = host.querySelectorAll('polygon.apex-logo-letter');
    expect(letterPolygons.length).toBe(4);
    expect(letterPolygons[0]?.getAttribute('points')).toBe('240,211 263.5,211 265.3,217.2 221.6,261.2');
  });

  it('expõe role="img" e aria-label quando configurado como não decorativo', () => {
    fixture.componentRef.setInput('decorative', false);
    fixture.componentRef.setInput('ariaLabel', 'Marca Oficial Apex Gestor');
    fixture.detectChanges();

    const svg = (fixture.nativeElement as HTMLElement).querySelector('svg.apex-logo-svg');
    expect(svg?.getAttribute('role')).toBe('img');
    expect(svg?.getAttribute('aria-hidden')).toBeNull();
    expect(svg?.getAttribute('aria-label')).toBe('Marca Oficial Apex Gestor');
  });
});
