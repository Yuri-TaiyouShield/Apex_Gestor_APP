import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  ViewChild,
  inject,
  input,
  output,
  signal
} from '@angular/core';
import { IonButton, IonIcon } from '@ionic/angular/standalone';

export interface ApexPhotoCaptureResult {
  file: File;
  blob: Blob;
  previewUrl: string;
  width: number;
  height: number;
  sizeBytes: number;
  mimeType: string;
}

const DEFAULT_MAX_DIMENSION = 1280;
const DEFAULT_MAX_BYTES = 2 * 1024 * 1024;
const JPEG_QUALITIES = [0.84, 0.74, 0.64, 0.54] as const;

@Component({
  selector: 'apex-photo-capture',
  standalone: true,
  imports: [IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="photo-wrap" [class.is-disabled]="disabled()">
      <div class="photo-header">
        <div class="photo-title-group">
          <strong class="photo-label">{{ label() }}</strong>
          @if (hint()) {
            <span class="photo-hint">{{ hint() }}</span>
          }
        </div>
        @if (metaSummary()) {
          <span class="apex-pill apex-pill--success">{{ metaSummary() }}</span>
        }
      </div>

      <input
        #fileInput
        type="file"
        accept="image/*"
        capture="environment"
        class="photo-native-input"
        [attr.aria-label]="label()"
        [disabled]="disabled() || processing()"
        (change)="onFileSelected($event)"
      />

      @if (previewUrl(); as url) {
        <div class="photo-preview-frame">
          <img [src]="url" [alt]="label() + ' — pré-visualização capturada'" class="photo-preview-img" />
        </div>
      }

      @if (errorMessage()) {
        <p class="photo-error" role="alert">{{ errorMessage() }}</p>
      }

      <div class="photo-actions">
        <ion-button
          type="button"
          color="primary"
          fill="outline"
          class="photo-btn"
          [disabled]="disabled() || processing()"
          (click)="openPicker()"
        >
          <ion-icon slot="start" name="camera-outline" aria-hidden="true"></ion-icon>
          {{ processing() ? 'Processando...' : (previewUrl() ? 'Trocar Foto' : 'Capturar / Selecionar Foto') }}
        </ion-button>

        @if (previewUrl()) {
          <ion-button
            type="button"
            color="medium"
            fill="outline"
            class="photo-btn"
            [disabled]="disabled() || processing()"
            (click)="clear()"
          >
            <ion-icon slot="start" name="trash-outline" aria-hidden="true"></ion-icon>
            Remover
          </ion-button>
        }
      </div>
    </div>
  `,
  styles: [`
    .photo-wrap {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-lg);
      display: grid;
      gap: 10px;
      padding: 12px;
    }

    .photo-wrap.is-disabled {
      opacity: 0.65;
      pointer-events: none;
    }

    .photo-header {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      justify-content: space-between;
    }

    .photo-title-group {
      display: grid;
      gap: 2px;
    }

    .photo-label {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
      font-weight: 700;
    }

    .photo-hint {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-2xs);
    }

    .photo-native-input {
      height: 1px;
      opacity: 0;
      overflow: hidden;
      position: absolute;
      width: 1px;
    }

    .photo-preview-frame {
      align-items: center;
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: flex;
      justify-content: center;
      max-height: 240px;
      overflow: hidden;
      padding: 6px;
    }

    .photo-preview-img {
      border-radius: var(--apex-radius-sm);
      max-height: 224px;
      max-width: 100%;
      object-fit: contain;
    }

    .photo-error {
      color: var(--apex-status-danger);
      font-size: var(--apex-font-size-xs);
      font-weight: 600;
      margin: 0;
    }

    .photo-actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      justify-content: flex-end;
    }

    .photo-btn {
      min-height: 44px;
    }
  `]
})
export class ApexPhotoCaptureComponent {
  @ViewChild('fileInput') fileInput?: ElementRef<HTMLInputElement>;

  private readonly destroyRef = inject(DestroyRef);

  readonly label = input('Foto Comprovante da Entrega');
  readonly hint = input('Redimensionada automaticamente (máx. 1280px, < 2MB).');
  readonly disabled = input(false);
  readonly maxDimension = input(DEFAULT_MAX_DIMENSION);
  readonly maxBytes = input(DEFAULT_MAX_BYTES);

  readonly photoCaptured = output<ApexPhotoCaptureResult>();
  readonly photoCleared = output<void>();
  readonly captureError = output<string>();

  readonly processing = signal(false);
  readonly previewUrl = signal<string | null>(null);
  readonly metaSummary = signal<string>('');
  readonly errorMessage = signal<string>('');

  private activeObjectUrl: string | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => this.revokeActiveUrl());
  }

  openPicker(): void {
    if (this.disabled() || this.processing()) return;
    this.fileInput?.nativeElement?.click();
  }

  clear(): void {
    this.revokeActiveUrl();
    this.previewUrl.set(null);
    this.metaSummary.set('');
    this.errorMessage.set('');
    if (this.fileInput?.nativeElement) {
      this.fileInput.nativeElement.value = '';
    }
    this.photoCleared.emit();
  }

  async onFileSelected(event: Event): Promise<void> {
    const inputEl = event.target as HTMLInputElement | null;
    const file = inputEl?.files?.[0];
    if (!file) return;
    await this.processFile(file);
  }

  async processFile(file: File): Promise<void> {
    if (!file.type || !file.type.startsWith('image/')) {
      const msg = 'Selecione um arquivo de imagem válido (JPEG, PNG ou WEBP).';
      this.errorMessage.set(msg);
      this.captureError.emit(msg);
      return;
    }

    this.processing.set(true);
    this.errorMessage.set('');
    try {
      const compressed = await this.compressImage(file, this.maxDimension(), this.maxBytes());
      this.revokeActiveUrl();
      const objectUrl = URL.createObjectURL(compressed.blob);
      this.activeObjectUrl = objectUrl;
      this.previewUrl.set(objectUrl);
      const kb = Math.max(1, Math.round(compressed.blob.size / 1024));
      this.metaSummary.set(`${compressed.width}×${compressed.height} · ${kb} KB`);
      this.photoCaptured.emit({
        file: compressed.file,
        blob: compressed.blob,
        previewUrl: objectUrl,
        width: compressed.width,
        height: compressed.height,
        sizeBytes: compressed.blob.size,
        mimeType: compressed.mimeType
      });
    } catch {
      const msg = 'Não foi possível processar a foto selecionada. Tente novamente.';
      this.errorMessage.set(msg);
      this.captureError.emit(msg);
    } finally {
      this.processing.set(false);
    }
  }

  private async compressImage(
    file: File,
    maxDim: number,
    maxBytes: number
  ): Promise<{ file: File; blob: Blob; width: number; height: number; mimeType: string }> {
    const img = await loadHtmlImage(file);
    const srcW = img.naturalWidth || img.width || 1;
    const srcH = img.naturalHeight || img.height || 1;
    const scale = Math.min(1, maxDim / Math.max(srcW, srcH));
    const targetW = Math.max(1, Math.round(srcW * scale));
    const targetH = Math.max(1, Math.round(srcH * scale));

    const canvas = document.createElement('canvas');
    canvas.width = targetW;
    canvas.height = targetH;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      throw new Error('Canvas 2D indisponível');
    }
    ctx.drawImage(img, 0, 0, targetW, targetH);

    const preferPng = file.type === 'image/png' && file.size <= maxBytes && scale === 1;
    if (preferPng) {
      const pngBlob = await exportCanvasBlob(canvas, 'image/png', 0.92);
      if (pngBlob.size <= maxBytes) {
        const outName = normalizePhotoFileName(file.name, 'png');
        return {
          file: new File([pngBlob], outName, { type: 'image/png' }),
          blob: pngBlob,
          width: targetW,
          height: targetH,
          mimeType: 'image/png'
        };
      }
    }

    let finalBlob: Blob = await exportCanvasBlob(canvas, 'image/jpeg', JPEG_QUALITIES[0]);
    for (let i = 1; i < JPEG_QUALITIES.length && finalBlob.size > maxBytes; i++) {
      finalBlob = await exportCanvasBlob(canvas, 'image/jpeg', JPEG_QUALITIES[i]);
    }
    if (finalBlob.size > maxBytes) {
      throw new Error('Imagem excede o tamanho máximo permitido após compressão.');
    }
    const outName = normalizePhotoFileName(file.name, 'jpg');
    return {
      file: new File([finalBlob], outName, { type: 'image/jpeg' }),
      blob: finalBlob,
      width: targetW,
      height: targetH,
      mimeType: 'image/jpeg'
    };
  }

  private revokeActiveUrl(): void {
    if (this.activeObjectUrl) {
      URL.revokeObjectURL(this.activeObjectUrl);
      this.activeObjectUrl = null;
    }
  }
}

function loadHtmlImage(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const objectUrl = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      URL.revokeObjectURL(objectUrl);
      resolve(img);
    };
    img.onerror = (err) => {
      URL.revokeObjectURL(objectUrl);
      reject(err);
    };
    img.src = objectUrl;
  });
}

function exportCanvasBlob(canvas: HTMLCanvasElement, mimeType: string, quality: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    if (typeof canvas.toBlob === 'function') {
      canvas.toBlob(
        (blob) => {
          if (blob) {
            resolve(blob);
          } else {
            reject(new Error('Falha ao gerar imagem comprimida.'));
          }
        },
        mimeType,
        quality
      );
      return;
    }
    const dataUrl = canvas.toDataURL(mimeType, quality);
    const raw = atob((dataUrl.split(',')[1] || ''));
    const bytes = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; i++) {
      bytes[i] = raw.charCodeAt(i);
    }
    resolve(new Blob([bytes], { type: mimeType }));
  });
}

function normalizePhotoFileName(originalName: string, ext: 'jpg' | 'png'): string {
  const base = (originalName || 'foto-pod').replace(/\.[^.]+$/, '').replace(/[^a-zA-Z0-9_-]/g, '_');
  return `${base || 'foto-pod'}.${ext}`;
}
