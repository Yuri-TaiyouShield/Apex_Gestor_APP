import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  ViewChild,
  input,
  output,
  signal
} from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

export interface ApexSignatureResult {
  blob: Blob;
  dataUrl: string;
  fileName: string;
  mimeType: 'image/png';
  sizeBytes: number;
}

interface StrokePoint {
  x: number;
  y: number;
}

@Component({
  selector: 'apex-signature-pad',
  standalone: true,
  imports: [IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="sig-wrap" [class.is-confirmed]="confirmed()" [class.is-disabled]="disabled()">
      <div class="sig-header">
        <div class="sig-title-group">
          <strong class="sig-label">{{ label() }}</strong>
          @if (hint()) {
            <span class="sig-hint">{{ hint() }}</span>
          }
        </div>
        @if (confirmed()) {
          <span class="apex-pill apex-pill--success">Assinatura confirmada</span>
        } @else if (hasStrokes()) {
          <span class="apex-pill apex-pill--warning">Aguardando confirmação</span>
        }
      </div>

      <div class="sig-stage" [style.height.px]="height()">
        <canvas
          #canvasRef
          class="sig-canvas"
          role="img"
          [attr.aria-label]="label() + ' — área de assinatura manuscrita'"
          (pointerdown)="onPointerDown($event)"
          (pointermove)="onPointerMove($event)"
          (pointerup)="onPointerUp($event)"
          (pointercancel)="onPointerUp($event)"
          (pointerleave)="onPointerUp($event)"
        ></canvas>
        @if (!hasStrokes()) {
          <span class="sig-placeholder" aria-hidden="true">Assine aqui com o dedo ou mouse</span>
        }
        <div class="sig-baseline" aria-hidden="true"></div>
      </div>

      <div class="sig-actions">
        <ion-button
          type="button"
          fill="outline"
          color="medium"
          class="sig-btn"
          [disabled]="disabled() || !hasStrokes()"
          (click)="clear()"
        >
          <ion-icon slot="start" name="trash-outline" aria-hidden="true"></ion-icon>
          Limpar
        </ion-button>
        <ion-button
          type="button"
          color="primary"
          class="sig-btn"
          [disabled]="disabled() || !hasStrokes() || exporting()"
          (click)="confirm()"
        >
          <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
          {{ confirmed() ? 'Atualizar Assinatura' : 'Confirmar Assinatura' }}
        </ion-button>
      </div>
    </div>
  `,
  styles: [`
    .sig-wrap {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-lg);
      display: grid;
      gap: 10px;
      padding: 12px;
    }

    .sig-wrap.is-confirmed {
      border-color: var(--apex-status-success);
    }

    .sig-wrap.is-disabled {
      opacity: 0.65;
      pointer-events: none;
    }

    .sig-header {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      justify-content: space-between;
    }

    .sig-title-group {
      display: grid;
      gap: 2px;
    }

    .sig-label {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
      font-weight: 700;
    }

    .sig-hint {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-2xs);
    }

    .sig-stage {
      background: var(--apex-bg-surface-muted);
      border: 1px dashed var(--apex-border-strong);
      border-radius: var(--apex-radius-md);
      overflow: hidden;
      position: relative;
      width: 100%;
    }

    .sig-canvas {
      cursor: crosshair;
      display: block;
      height: 100%;
      touch-action: none;
      user-select: none;
      width: 100%;
    }

    .sig-placeholder {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      left: 50%;
      pointer-events: none;
      position: absolute;
      top: 46%;
      transform: translate(-50%, -50%);
      white-space: nowrap;
    }

    .sig-baseline {
      border-bottom: 1px solid var(--apex-border-strong);
      bottom: 24px;
      left: 16px;
      pointer-events: none;
      position: absolute;
      right: 16px;
    }

    .sig-actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      justify-content: flex-end;
    }

    .sig-btn {
      min-height: 44px;
    }
  `]
})
export class ApexSignaturePadComponent implements AfterViewInit {
  @ViewChild('canvasRef') canvasRef?: ElementRef<HTMLCanvasElement>;

  readonly label = input('Assinatura do Recebedor');
  readonly hint = input('Use o dedo ou mouse para assinar dentro da área pontilhada.');
  readonly disabled = input(false);
  readonly height = input(180);
  readonly strokeWidth = input(2.4);
  readonly fileName = input('assinatura-pod.png');

  readonly signatureConfirmed = output<ApexSignatureResult>();
  readonly signatureCleared = output<void>();

  readonly hasStrokes = signal(false);
  readonly confirmed = signal(false);
  readonly exporting = signal(false);

  private drawing = false;
  private activePointerId: number | null = null;
  private strokes: StrokePoint[][] = [];
  private currentStroke: StrokePoint[] = [];

  ngAfterViewInit(): void {
    this.syncCanvasSize();
  }

  onPointerDown(event: PointerEvent): void {
    if (this.disabled()) return;
    const canvas = this.canvasRef?.nativeElement;
    if (!canvas) return;
    this.ensureCanvasInitialized(canvas);

    event.preventDefault();
    this.drawing = true;
    this.activePointerId = event.pointerId;
    if (typeof canvas.setPointerCapture === 'function') {
      try {
        canvas.setPointerCapture(event.pointerId);
      } catch {
        // Synthetic pointer events in headless tests may not have an active pointerId
      }
    }

    const pt = this.extractPoint(canvas, event);
    this.currentStroke = [pt];
    this.strokes = [...this.strokes, this.currentStroke];
    this.hasStrokes.set(true);
    this.confirmed.set(false);
    this.drawDot(canvas, pt);
  }

  onPointerMove(event: PointerEvent): void {
    if (!this.drawing || this.disabled()) return;
    if (this.activePointerId !== null && event.pointerId !== this.activePointerId) return;
    const canvas = this.canvasRef?.nativeElement;
    if (!canvas) return;

    event.preventDefault();
    const prev = this.currentStroke[this.currentStroke.length - 1];
    const next = this.extractPoint(canvas, event);
    this.currentStroke.push(next);
    if (prev) {
      this.drawSegment(canvas, prev, next);
    }
  }

  onPointerUp(event: PointerEvent): void {
    if (!this.drawing) return;
    if (this.activePointerId !== null && event.pointerId !== this.activePointerId) return;
    const canvas = this.canvasRef?.nativeElement;
    if (canvas && typeof canvas.releasePointerCapture === 'function') {
      try {
        canvas.releasePointerCapture(event.pointerId);
      } catch {
        // Ignore when capture was not active
      }
    }
    this.drawing = false;
    this.activePointerId = null;
    this.currentStroke = [];
  }

  clear(): void {
    this.strokes = [];
    this.currentStroke = [];
    this.drawing = false;
    this.activePointerId = null;
    this.hasStrokes.set(false);
    this.confirmed.set(false);

    const canvas = this.canvasRef?.nativeElement;
    if (canvas) {
      const ctx = canvas.getContext('2d');
      ctx?.clearRect(0, 0, canvas.width, canvas.height);
    }
    this.signatureCleared.emit();
  }

  async confirm(): Promise<void> {
    if (!this.hasStrokes() || this.disabled()) return;
    const canvas = this.canvasRef?.nativeElement;
    if (!canvas) return;

    this.exporting.set(true);
    try {
      const exportCanvas = this.renderExportCanvas(canvas);
      const dataUrl = exportCanvas.toDataURL('image/png');
      const blob = await this.canvasToPngBlob(exportCanvas, dataUrl);
      this.confirmed.set(true);
      this.signatureConfirmed.emit({
        blob,
        dataUrl,
        fileName: this.fileName(),
        mimeType: 'image/png',
        sizeBytes: blob.size
      });
    } finally {
      this.exporting.set(false);
    }
  }

  private syncCanvasSize(): void {
    const canvas = this.canvasRef?.nativeElement;
    if (!canvas) return;
    const width = Math.max(canvas.clientWidth || 320, 240);
    const height = Math.max(canvas.clientHeight || this.height(), 120);
    canvas.width = width;
    canvas.height = height;
    this.redrawAll(canvas);
  }

  private ensureCanvasInitialized(canvas: HTMLCanvasElement): void {
    if (canvas.width <= 0 || canvas.height <= 0) {
      this.syncCanvasSize();
    }
  }

  private extractPoint(canvas: HTMLCanvasElement, event: PointerEvent): StrokePoint {
    const rect = canvas.getBoundingClientRect();
    const width = rect.width > 0 ? rect.width : canvas.width || 320;
    const height = rect.height > 0 ? rect.height : canvas.height || this.height();
    const scaleX = canvas.width / width;
    const scaleY = canvas.height / height;
    return {
      x: (event.clientX - rect.left) * scaleX,
      y: (event.clientY - rect.top) * scaleY
    };
  }

  private resolveInkColor(canvas: HTMLCanvasElement): string {
    const token = getComputedStyle(canvas).getPropertyValue('--apex-text-primary').trim();
    return token || 'currentColor';
  }

  private drawDot(canvas: HTMLCanvasElement, pt: StrokePoint): void {
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = this.resolveInkColor(canvas);
    ctx.beginPath();
    ctx.arc(pt.x, pt.y, this.strokeWidth() / 2, 0, Math.PI * 2);
    ctx.fill();
  }

  private drawSegment(canvas: HTMLCanvasElement, from: StrokePoint, to: StrokePoint): void {
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.strokeStyle = this.resolveInkColor(canvas);
    ctx.lineWidth = this.strokeWidth();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.beginPath();
    ctx.moveTo(from.x, from.y);
    ctx.lineTo(to.x, to.y);
    ctx.stroke();
  }

  private redrawAll(canvas: HTMLCanvasElement): void {
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    for (const stroke of this.strokes) {
      if (stroke.length === 1) {
        this.drawDot(canvas, stroke[0]);
      } else {
        for (let i = 1; i < stroke.length; i++) {
          this.drawSegment(canvas, stroke[i - 1], stroke[i]);
        }
      }
    }
  }

  private renderExportCanvas(source: HTMLCanvasElement): HTMLCanvasElement {
    const out = document.createElement('canvas');
    out.width = Math.max(source.width, 320);
    out.height = Math.max(source.height, 140);
    const ctx = out.getContext('2d');
    if (ctx) {
      // Export PNG with high-contrast light paper background and dark ink so POD stays legible across Light/Dark themes and PDFs
      ctx.fillStyle = 'rgb(255, 255, 255)';
      ctx.fillRect(0, 0, out.width, out.height);
      ctx.strokeStyle = 'rgb(15, 23, 42)';
      ctx.fillStyle = 'rgb(15, 23, 42)';
      ctx.lineWidth = this.strokeWidth();
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      for (const stroke of this.strokes) {
        if (stroke.length === 1) {
          ctx.beginPath();
          ctx.arc(stroke[0].x, stroke[0].y, this.strokeWidth() / 2, 0, Math.PI * 2);
          ctx.fill();
        } else if (stroke.length > 1) {
          ctx.beginPath();
          ctx.moveTo(stroke[0].x, stroke[0].y);
          for (let i = 1; i < stroke.length; i++) {
            ctx.lineTo(stroke[i].x, stroke[i].y);
          }
          ctx.stroke();
        }
      }
    }
    return out;
  }

  private canvasToPngBlob(canvas: HTMLCanvasElement, fallbackDataUrl: string): Promise<Blob> {
    return new Promise((resolve) => {
      if (typeof canvas.toBlob === 'function') {
        canvas.toBlob((blob) => {
          if (blob && blob.size > 0) {
            resolve(blob);
          } else {
            resolve(dataUrlToBlob(fallbackDataUrl, 'image/png'));
          }
        }, 'image/png');
      } else {
        resolve(dataUrlToBlob(fallbackDataUrl, 'image/png'));
      }
    });
  }
}

function dataUrlToBlob(dataUrl: string, fallbackMime: string): Blob {
  const parts = dataUrl.split(',');
  const mimeMatch = parts[0]?.match(/:(.*?);/);
  const mime = mimeMatch?.[1] || fallbackMime;
  const raw = atob(parts[1] || '');
  const bytes = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) {
    bytes[i] = raw.charCodeAt(i);
  }
  return new Blob([bytes], { type: mime });
}
