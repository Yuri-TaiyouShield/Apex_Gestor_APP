import { TestBed } from '@angular/core/testing';

import { registerLazyIcons } from '../../../core/lazy-icons';
import { ApexSignaturePadComponent, ApexSignatureResult } from './apex-signature-pad.component';

describe('ApexSignaturePadComponent', () => {
  beforeEach(() => {
    registerLazyIcons();
    TestBed.configureTestingModule({
      imports: [ApexSignaturePadComponent]
    });
  });

  function dispatchPointer(
    canvas: HTMLCanvasElement,
    type: string,
    clientX: number,
    clientY: number,
    pointerId = 1
  ): void {
    const evt = new PointerEvent(type, {
      clientX,
      clientY,
      pointerId,
      bubbles: true,
      cancelable: true
    });
    canvas.dispatchEvent(evt);
  }

  it('desenha traco com pointer events, confirma emitindo PNG Blob/dataUrl e limpa corretamente', async () => {
    const fixture = TestBed.createComponent(ApexSignaturePadComponent);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const canvas = fixture.nativeElement.querySelector('canvas') as HTMLCanvasElement;
    expect(canvas).toBeTruthy();
    expect(cmp.hasStrokes()).toBeFalse();

    const confirmedResults: ApexSignatureResult[] = [];
    let clearedCount = 0;
    cmp.signatureConfirmed.subscribe((r) => confirmedResults.push(r));
    cmp.signatureCleared.subscribe(() => clearedCount++);

    // Stroke 1: move across canvas
    dispatchPointer(canvas, 'pointerdown', 20, 20, 1);
    dispatchPointer(canvas, 'pointermove', 60, 40, 1);
    dispatchPointer(canvas, 'pointermove', 110, 55, 1);
    dispatchPointer(canvas, 'pointerup', 110, 55, 1);
    fixture.detectChanges();

    expect(cmp.hasStrokes()).toBeTrue();
    expect(cmp.confirmed()).toBeFalse();

    // Confirm export
    await cmp.confirm();
    fixture.detectChanges();

    expect(cmp.confirmed()).toBeTrue();
    expect(confirmedResults.length).toBe(1);
    expect(confirmedResults[0].mimeType).toBe('image/png');
    expect(confirmedResults[0].dataUrl.startsWith('data:image/png;base64,')).toBeTrue();
    expect(confirmedResults[0].blob.size).toBeGreaterThan(0);
    expect(confirmedResults[0].fileName).toBe('assinatura-pod.png');

    // Clear resets state
    cmp.clear();
    fixture.detectChanges();
    expect(cmp.hasStrokes()).toBeFalse();
    expect(cmp.confirmed()).toBeFalse();
    expect(clearedCount).toBe(1);
  });

  it('usa fallback de dataUrl quando canvas.toBlob retorna null e ignora entrada quando desabilitado', async () => {
    const fixture = TestBed.createComponent(ApexSignaturePadComponent);
    fixture.componentRef.setInput('disabled', true);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const canvas = fixture.nativeElement.querySelector('canvas') as HTMLCanvasElement;

    // Disabled ignores pointer
    dispatchPointer(canvas, 'pointerdown', 10, 10, 2);
    expect(cmp.hasStrokes()).toBeFalse();

    // Re-enable and draw single dot + force toBlob returning null
    fixture.componentRef.setInput('disabled', false);
    fixture.detectChanges();
    dispatchPointer(canvas, 'pointerdown', 25, 25, 3);
    dispatchPointer(canvas, 'pointerup', 25, 25, 3);

    const origToBlob = HTMLCanvasElement.prototype.toBlob;
    spyOn(HTMLCanvasElement.prototype, 'toBlob').and.callFake((cb: BlobCallback) => cb(null));

    const results: ApexSignatureResult[] = [];
    cmp.signatureConfirmed.subscribe((r) => results.push(r));
    await cmp.confirm();

    expect(results.length).toBe(1);
    expect(results[0].blob.size).toBeGreaterThan(0);
    expect(results[0].blob.type).toBe('image/png');

    HTMLCanvasElement.prototype.toBlob = origToBlob;
  });
});
