import { TestBed } from '@angular/core/testing';

import { registerLazyIcons } from '../../../core/lazy-icons';
import { ApexPhotoCaptureComponent, ApexPhotoCaptureResult } from './apex-photo-capture.component';

describe('ApexPhotoCaptureComponent', () => {
  beforeEach(() => {
    registerLazyIcons();
    TestBed.configureTestingModule({
      imports: [ApexPhotoCaptureComponent]
    });
  });

  async function createTestImageFile(width: number, height: number, name = 'entrega.jpg'): Promise<File> {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.fillStyle = 'rgb(30, 64, 175)';
      ctx.fillRect(0, 0, width, height);
      ctx.fillStyle = 'rgb(255, 255, 255)';
      ctx.fillRect(10, 10, Math.max(10, width / 2), Math.max(10, height / 2));
    }
    const blob = await new Promise<Blob>((resolve) =>
      canvas.toBlob((b) => resolve(b ?? new Blob(['x'], { type: 'image/jpeg' })), 'image/jpeg', 0.9)
    );
    return new File([blob], name, { type: 'image/jpeg' });
  }

  it('rejeita arquivo nao-imagem emitindo captureError', async () => {
    const fixture = TestBed.createComponent(ApexPhotoCaptureComponent);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    const errors: string[] = [];
    cmp.captureError.subscribe((e) => errors.push(e));

    const badFile = new File(['texto puro'], 'nota.txt', { type: 'text/plain' });
    await cmp.processFile(badFile);
    fixture.detectChanges();

    expect(errors.length).toBe(1);
    expect(cmp.errorMessage()).toContain('imagem válido');
    expect(cmp.previewUrl()).toBeNull();
  });

  it('redimensiona imagem acima do limite maxDimension, gera preview, limpa e revoga ObjectURL no destroy', async () => {
    const fixture = TestBed.createComponent(ApexPhotoCaptureComponent);
    fixture.componentRef.setInput('maxDimension', 320);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    const revokeSpy = spyOn(URL, 'revokeObjectURL').and.callThrough();
    const captured: ApexPhotoCaptureResult[] = [];
    let clearedCount = 0;
    cmp.photoCaptured.subscribe((res) => captured.push(res));
    cmp.photoCleared.subscribe(() => clearedCount++);

    const bigFile = await createTestImageFile(640, 480, 'foto-grande.jpg');
    await cmp.processFile(bigFile);
    fixture.detectChanges();

    expect(captured.length).toBe(1);
    expect(captured[0].width).toBe(320);
    expect(captured[0].height).toBe(240);
    expect(captured[0].blob.size).toBeGreaterThan(0);
    expect(captured[0].file.name).toBe('foto-grande.jpg');
    expect(cmp.previewUrl()).toBeTruthy();
    expect(cmp.metaSummary()).toContain('320×240');

    cmp.clear();
    fixture.detectChanges();
    expect(cmp.previewUrl()).toBeNull();
    expect(clearedCount).toBe(1);
    expect(revokeSpy).toHaveBeenCalled();

    // Capturar novamente e destruir componente para garantir revoke no destroy
    await cmp.processFile(bigFile);
    fixture.detectChanges();
    const countBeforeDestroy = revokeSpy.calls.count();
    fixture.destroy();
    expect(revokeSpy.calls.count()).toBeGreaterThan(countBeforeDestroy);
  });
});
