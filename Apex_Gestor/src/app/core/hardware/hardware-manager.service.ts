import { Injectable, signal } from '@angular/core';

import {
  ElectronHardwareAdapter,
  HardwareCompositeAdapter,
  SimulatedHardwareAdapter,
  WebSerialHardwareAdapter
} from './hardware-adapters';
import {
  BarcodeScanResult,
  CashDrawerResult,
  HardwareDeviceStatus,
  HardwareTransportMode,
  PrintExecutionResult,
  ReceiptPrintDocument,
  ScaleProtocol,
  ScaleReadingResult,
  TefTransactionRequest,
  TefTransactionResult
} from './hardware.ports';

@Injectable({ providedIn: 'root' })
export class HardwareManagerService {
  private adapter: HardwareCompositeAdapter = this.createDefaultAdapter();

  readonly activeMode = signal<HardwareTransportMode>(this.adapter.transportMode);
  readonly devices = signal<HardwareDeviceStatus[]>([]);
  readonly lastReceiptPreview = signal<string>('');
  readonly lastPrintedDoc = signal<ReceiptPrintDocument | null>(null);
  readonly lastError = signal<string | null>(null);

  constructor() {
    void this.probeAll();
  }

  supportsWebSerial(): boolean {
    return WebSerialHardwareAdapter.isSupported();
  }

  useSimulator(): void {
    this.adapter = new SimulatedHardwareAdapter();
    this.activeMode.set('simulation');
    this.lastError.set(null);
    void this.probeAll();
  }

  async enableWebSerialPrinter(): Promise<void> {
    const webSerial = this.ensureWebSerialAdapter();
    await webSerial.connectPrinter();
    await this.probeAll();
  }

  async enableWebSerialScale(): Promise<void> {
    const webSerial = this.ensureWebSerialAdapter();
    await webSerial.connectScale();
    await this.probeAll();
  }

  async recoverConnections(): Promise<HardwareDeviceStatus[]> {
    if (this.adapter instanceof WebSerialHardwareAdapter) {
      await this.adapter.disconnectAll();
    }
    this.adapter = this.createDefaultAdapter();
    this.activeMode.set(this.adapter.transportMode);
    this.lastError.set(null);
    return this.probeAll();
  }

  async probeAll(): Promise<HardwareDeviceStatus[]> {
    try {
      const list = await this.adapter.probe();
      this.devices.set(list);
      return list;
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Falha ao sondar periféricos.';
      this.lastError.set(message);
      this.adapter = new SimulatedHardwareAdapter();
      this.activeMode.set('simulation');
      const simList = await this.adapter.probe();
      this.devices.set(simList);
      return simList;
    }
  }

  async printReceipt(doc: ReceiptPrintDocument): Promise<PrintExecutionResult> {
    this.lastPrintedDoc.set(doc);
    try {
      const res = await this.adapter.printReceipt(doc);
      this.lastReceiptPreview.set(res.previewText);
      if (!res.ok && res.error) {
        this.lastError.set(res.error);
      } else {
        this.lastError.set(null);
      }
      return res;
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Falha na impressão.';
      this.lastError.set(message);
      const fallback = await new SimulatedHardwareAdapter().printReceipt(doc);
      this.lastReceiptPreview.set(fallback.previewText);
      return { ...fallback, error: message };
    }
  }

  async reprintLastReceipt(): Promise<PrintExecutionResult | null> {
    const last = this.lastPrintedDoc();
    if (!last) {
      return null;
    }
    return this.printReceipt(last);
  }

  async openCashDrawer(pin = 0): Promise<CashDrawerResult> {
    try {
      const res = await this.adapter.openDrawer(pin);
      this.lastError.set(res.ok ? null : (res.error ?? 'Falha ao abrir gaveta.'));
      return res;
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Falha ao abrir gaveta.';
      this.lastError.set(message);
      return new SimulatedHardwareAdapter().openDrawer(pin);
    }
  }

  parseBarcode(
    rawScan: string,
    options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }
  ): BarcodeScanResult {
    return this.adapter.parseBarcode(rawScan, options);
  }

  readScaleWeight(options?: {
    protocol?: ScaleProtocol;
    simulatedWeightKg?: number;
    simulatedRawFrame?: string;
  }): Promise<ScaleReadingResult> {
    return this.adapter.readWeight(options);
  }

  parseScaleFrame(rawFrame: string, protocol: ScaleProtocol = 'auto'): ScaleReadingResult {
    return this.adapter.parseFrame(rawFrame, protocol);
  }

  authorizeTef(request: TefTransactionRequest): Promise<TefTransactionResult> {
    return this.adapter.authorize(request);
  }

  private ensureWebSerialAdapter(): WebSerialHardwareAdapter {
    if (this.adapter instanceof WebSerialHardwareAdapter) {
      return this.adapter;
    }
    const next = new WebSerialHardwareAdapter();
    this.adapter = next;
    this.activeMode.set('web-serial');
    return next;
  }

  private createDefaultAdapter(): HardwareCompositeAdapter {
    if (typeof globalThis.window !== 'undefined' && globalThis.window.apexDesktop?.hardware) {
      return new ElectronHardwareAdapter();
    }
    return new SimulatedHardwareAdapter();
  }
}
