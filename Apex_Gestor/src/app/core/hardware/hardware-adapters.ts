import { EscPosEncoder } from './esc-pos.encoder';
import { parseEan13ScaleBarcode, parseScaleSerialFrame } from './hardware-parsers';
import {
  BarcodeScanResult,
  BarcodeScannerPort,
  CashDrawerPort,
  CashDrawerResult,
  ElectronicScalePort,
  HardwareDeviceStatus,
  HardwareTransportMode,
  PrintExecutionResult,
  ReceiptPrintDocument,
  ScaleProtocol,
  ScaleReadingResult,
  TefPinpadPort,
  TefTransactionRequest,
  TefTransactionResult,
  ThermalPrinterPort
} from './hardware.ports';

export interface WebSerialPortLike {
  readable: ReadableStream<Uint8Array> | null;
  writable: WritableStream<Uint8Array> | null;
  open(options: { baudRate: number }): Promise<void>;
  close(): Promise<void>;
}

export interface NavigatorWithSerial {
  serial?: {
    requestPort(): Promise<WebSerialPortLike>;
  };
}

export interface HardwareCompositeAdapter
  extends ThermalPrinterPort,
    CashDrawerPort,
    BarcodeScannerPort,
    ElectronicScalePort,
    TefPinpadPort {
  readonly transportMode: HardwareTransportMode;
  probe(): Promise<HardwareDeviceStatus[]>;
}

export class SimulatedHardwareAdapter implements HardwareCompositeAdapter {
  readonly transportMode: HardwareTransportMode = 'simulation';

  async probe(): Promise<HardwareDeviceStatus[]> {
    const now = Date.now();
    return [
      {
        device: 'printer',
        label: 'Impressora Térmica ESC/POS',
        mode: 'simulation',
        state: 'simulation',
        simulated: true,
        detail: 'Modo simulador ativo (nenhuma impressora física vinculada)',
        checkedAt: now
      },
      {
        device: 'cashDrawer',
        label: 'Gaveta de Dinheiro',
        mode: 'simulation',
        state: 'simulation',
        simulated: true,
        detail: 'Modo simulador ativo (pulso ESC/POS p)',
        checkedAt: now
      },
      {
        device: 'barcodeScanner',
        label: 'Leitor de Código de Barras',
        mode: 'simulation',
        state: 'connected',
        simulated: false,
        detail: 'Keyboard Wedge HID + parser EAN-13 balança ativo',
        checkedAt: now
      },
      {
        device: 'scale',
        label: 'Balança Eletrônica',
        mode: 'simulation',
        state: 'simulation',
        simulated: true,
        detail: 'Simulador Toledo Prix / Filizola / Urano ativo',
        checkedAt: now
      },
      {
        device: 'tefPinpad',
        label: 'TEF / Pinpad',
        mode: 'simulation',
        state: 'simulation',
        simulated: true,
        detail: 'Contrato desacoplado em modo diagnóstico (autorização real exige rede)',
        checkedAt: now
      }
    ];
  }

  async printReceipt(doc: ReceiptPrintDocument): Promise<PrintExecutionResult> {
    const encoded = EscPosEncoder.buildReceipt(doc);
    return {
      ok: true,
      simulated: true,
      mode: 'simulation',
      bytesWritten: encoded.bytes.length,
      previewText: encoded.previewText,
      rawBytes: encoded.bytes,
      timestamp: Date.now()
    };
  }

  async openDrawer(pin = 0): Promise<CashDrawerResult> {
    const { bytes } = new EscPosEncoder().drawerPulse(pin).encode();
    const commandHex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return {
      ok: true,
      simulated: true,
      mode: 'simulation',
      commandHex,
      timestamp: Date.now()
    };
  }

  parseBarcode(
    rawScan: string,
    options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }
  ): BarcodeScanResult {
    return parseEan13ScaleBarcode(rawScan, options);
  }

  async readWeight(options?: {
    protocol?: ScaleProtocol;
    simulatedWeightKg?: number;
    simulatedRawFrame?: string;
  }): Promise<ScaleReadingResult> {
    const weightKg = options?.simulatedWeightKg ?? 1.25;
    const rawFrame =
      options?.simulatedRawFrame
      ?? `\x02${String(Math.round(weightKg * 1000)).padStart(5, '0')}\x03`;
    return parseScaleSerialFrame(rawFrame, options?.protocol ?? 'auto', 'simulation');
  }

  parseFrame(rawFrame: string, protocol: ScaleProtocol = 'auto'): ScaleReadingResult {
    return parseScaleSerialFrame(rawFrame, protocol, 'simulation');
  }

  async authorize(request: TefTransactionRequest): Promise<TefTransactionResult> {
    return {
      approved: false,
      simulated: true,
      requiresOnlineConnection: true,
      message: `Simulador TEF (${request.paymentType} R$ ${request.amount.toFixed(2)}): autorização real requer terminal TEF online.`
    };
  }
}

export class ElectronHardwareAdapter implements HardwareCompositeAdapter {
  readonly transportMode: HardwareTransportMode = 'electron';
  private readonly fallbackSimulator = new SimulatedHardwareAdapter();

  private get hw() {
    const bridge = globalThis.window?.apexDesktop?.hardware;
    if (!bridge) {
      throw new Error('Electron hardware bridge indisponível.');
    }
    return bridge;
  }

  async probe(): Promise<HardwareDeviceStatus[]> {
    const res = await this.hw.probe();
    const checkedAt = res.checkedAt ?? Date.now();
    const mapState = (entry?: { status: string; reachable: boolean; detail: string }, defaultSim = true) => ({
      state: (entry?.reachable ? 'connected' : entry?.status === 'simulation' ? 'simulation' : 'disconnected') as HardwareDeviceStatus['state'],
      simulated: entry?.status === 'simulation' ? true : (defaultSim && !entry?.reachable),
      detail: entry?.detail ?? 'Sem resposta'
    });

    const printer = mapState(res.checks['printer']);
    const drawer = mapState(res.checks['cashDrawer']);
    const scale = mapState(res.checks['scale']);
    const scanner = mapState(res.checks['barcodeScanner'], false);

    return [
      { device: 'printer', label: 'Impressora Térmica ESC/POS', mode: 'electron', ...printer, checkedAt },
      { device: 'cashDrawer', label: 'Gaveta de Dinheiro', mode: 'electron', ...drawer, checkedAt },
      { device: 'barcodeScanner', label: 'Leitor de Código de Barras', mode: 'electron', ...scanner, simulated: false, checkedAt },
      { device: 'scale', label: 'Balança Eletrônica', mode: 'electron', ...scale, checkedAt },
      {
        device: 'tefPinpad',
        label: 'TEF / Pinpad',
        mode: 'electron',
        state: 'simulation',
        simulated: true,
        detail: 'Adaptador TEF desacoplado (requer provedor online)',
        checkedAt
      }
    ];
  }

  async printReceipt(doc: ReceiptPrintDocument): Promise<PrintExecutionResult> {
    const encoded = EscPosEncoder.buildReceipt(doc);
    const res = await this.hw.printReceipt({
      transport: 'simulation',
      receipt: doc as unknown as Record<string, unknown>
    });
    return {
      ok: res.ok,
      simulated: res.mode === 'simulation',
      mode: 'electron',
      bytesWritten: res.bytesWritten || encoded.bytes.length,
      previewText: res.previewText || encoded.previewText,
      rawBytes: encoded.bytes,
      timestamp: res.timestamp
    };
  }

  async openDrawer(pin = 0): Promise<CashDrawerResult> {
    const res = await this.hw.openCashDrawer({ transport: 'simulation', pin });
    return {
      ok: res.ok,
      simulated: res.mode === 'simulation',
      mode: 'electron',
      commandHex: res.commandHex,
      timestamp: res.timestamp
    };
  }

  parseBarcode(
    rawScan: string,
    options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }
  ): BarcodeScanResult {
    return parseEan13ScaleBarcode(rawScan, options);
  }

  async readWeight(options?: {
    protocol?: ScaleProtocol;
    simulatedWeightKg?: number;
    simulatedRawFrame?: string;
  }): Promise<ScaleReadingResult> {
    const res = await this.hw.readScaleWeight({
      transport: 'simulation',
      protocol: options?.protocol ?? 'auto',
      simulatedWeightKg: options?.simulatedWeightKg,
      simulatedRawFrame: options?.simulatedRawFrame
    });
    return {
      ok: res.ok,
      simulated: res.mode === 'simulation',
      mode: 'electron',
      protocol: res.protocol,
      weightKg: res.weightKg,
      weightGrams: res.weightGrams,
      stable: res.stable,
      unit: 'kg',
      raw: res.raw,
      timestamp: res.timestamp,
      error: res.error
    };
  }

  parseFrame(rawFrame: string, protocol: ScaleProtocol = 'auto'): ScaleReadingResult {
    return parseScaleSerialFrame(rawFrame, protocol, 'electron');
  }

  authorize(request: TefTransactionRequest): Promise<TefTransactionResult> {
    return this.fallbackSimulator.authorize(request);
  }
}

export class WebSerialHardwareAdapter implements HardwareCompositeAdapter {
  readonly transportMode: HardwareTransportMode = 'web-serial';
  private printerPort: WebSerialPortLike | null = null;
  private scalePort: WebSerialPortLike | null = null;
  private readonly fallback = new SimulatedHardwareAdapter();

  static isSupported(): boolean {
    const nav = globalThis.navigator as unknown as NavigatorWithSerial | undefined;
    return Boolean(nav?.serial && typeof nav.serial.requestPort === 'function');
  }

  async connectPrinter(baudRate = 9600): Promise<void> {
    const nav = globalThis.navigator as unknown as NavigatorWithSerial | undefined;
    if (!nav?.serial) {
      throw new Error('Web Serial API não suportada neste navegador.');
    }
    const port = await nav.serial.requestPort();
    await port.open({ baudRate });
    this.printerPort = port;
  }

  async connectScale(baudRate = 9600): Promise<void> {
    const nav = globalThis.navigator as unknown as NavigatorWithSerial | undefined;
    if (!nav?.serial) {
      throw new Error('Web Serial API não suportada neste navegador.');
    }
    const port = await nav.serial.requestPort();
    await port.open({ baudRate });
    this.scalePort = port;
  }

  async disconnectAll(): Promise<void> {
    const ports = [this.printerPort, this.scalePort];
    this.printerPort = null;
    this.scalePort = null;
    for (const port of ports) {
      if (port) {
        try {
          await port.close();
        } catch {
          // Ignore close errors on already-disconnected USB/Serial devices.
        }
      }
    }
  }

  async probe(): Promise<HardwareDeviceStatus[]> {
    const now = Date.now();
    return [
      {
        device: 'printer',
        label: 'Impressora Térmica (Web Serial)',
        mode: 'web-serial',
        state: this.printerPort ? 'connected' : 'disconnected',
        simulated: !this.printerPort,
        detail: this.printerPort ? 'Porta serial conectada' : 'Conecte uma porta USB/Serial ou use simulador',
        checkedAt: now
      },
      {
        device: 'cashDrawer',
        label: 'Gaveta de Dinheiro (Web Serial)',
        mode: 'web-serial',
        state: this.printerPort ? 'connected' : 'disconnected',
        simulated: !this.printerPort,
        detail: this.printerPort ? 'Acionamento via impressora serial' : 'Aguardando porta serial da impressora',
        checkedAt: now
      },
      {
        device: 'barcodeScanner',
        label: 'Leitor de Código de Barras',
        mode: 'web-serial',
        state: 'connected',
        simulated: false,
        detail: 'Keyboard Wedge HID + parser EAN-13 ativo',
        checkedAt: now
      },
      {
        device: 'scale',
        label: 'Balança Serial (Web Serial)',
        mode: 'web-serial',
        state: this.scalePort ? 'connected' : 'disconnected',
        simulated: !this.scalePort,
        detail: this.scalePort ? 'Porta serial conectada' : 'Conecte a balança serial ou use simulador',
        checkedAt: now
      },
      {
        device: 'tefPinpad',
        label: 'TEF / Pinpad',
        mode: 'web-serial',
        state: 'simulation',
        simulated: true,
        detail: 'TEF desacoplado (requer provedor online)',
        checkedAt: now
      }
    ];
  }

  async printReceipt(doc: ReceiptPrintDocument): Promise<PrintExecutionResult> {
    const encoded = EscPosEncoder.buildReceipt(doc);
    if (!this.printerPort?.writable) {
      return this.fallback.printReceipt(doc);
    }
    const writer = this.printerPort.writable.getWriter();
    try {
      await writer.write(encoded.bytes);
      return {
        ok: true,
        simulated: false,
        mode: 'web-serial',
        bytesWritten: encoded.bytes.length,
        previewText: encoded.previewText,
        rawBytes: encoded.bytes,
        timestamp: Date.now()
      };
    } catch (err) {
      this.printerPort = null;
      return {
        ok: false,
        simulated: false,
        mode: 'web-serial',
        bytesWritten: 0,
        previewText: encoded.previewText,
        rawBytes: encoded.bytes,
        timestamp: Date.now(),
        error: err instanceof Error ? err.message : 'Falha na porta serial da impressora'
      };
    } finally {
      writer.releaseLock();
    }
  }

  async openDrawer(pin = 0): Promise<CashDrawerResult> {
    const { bytes } = new EscPosEncoder().drawerPulse(pin).encode();
    const commandHex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    if (!this.printerPort?.writable) {
      return this.fallback.openDrawer(pin);
    }
    const writer = this.printerPort.writable.getWriter();
    try {
      await writer.write(bytes);
      return {
        ok: true,
        simulated: false,
        mode: 'web-serial',
        commandHex,
        timestamp: Date.now()
      };
    } catch (err) {
      this.printerPort = null;
      return {
        ok: false,
        simulated: false,
        mode: 'web-serial',
        commandHex,
        timestamp: Date.now(),
        error: err instanceof Error ? err.message : 'Falha ao acionar gaveta serial'
      };
    } finally {
      writer.releaseLock();
    }
  }

  parseBarcode(
    rawScan: string,
    options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }
  ): BarcodeScanResult {
    return parseEan13ScaleBarcode(rawScan, options);
  }

  async readWeight(options?: {
    protocol?: ScaleProtocol;
    simulatedWeightKg?: number;
    simulatedRawFrame?: string;
  }): Promise<ScaleReadingResult> {
    if (!this.scalePort?.readable) {
      return this.fallback.readWeight(options);
    }
    const reader = this.scalePort.readable.getReader();
    try {
      const { value } = await reader.read();
      const decoded = value ? new TextDecoder().decode(value) : '';
      return parseScaleSerialFrame(decoded, options?.protocol ?? 'auto', 'web-serial');
    } catch (err) {
      this.scalePort = null;
      return {
        ok: false,
        simulated: false,
        mode: 'web-serial',
        protocol: options?.protocol ?? 'auto',
        weightKg: 0,
        weightGrams: 0,
        stable: false,
        unit: 'kg',
        raw: '',
        timestamp: Date.now(),
        error: err instanceof Error ? err.message : 'Balança desconectada'
      };
    } finally {
      reader.releaseLock();
    }
  }

  parseFrame(rawFrame: string, protocol: ScaleProtocol = 'auto'): ScaleReadingResult {
    return parseScaleSerialFrame(rawFrame, protocol, 'web-serial');
  }

  authorize(request: TefTransactionRequest): Promise<TefTransactionResult> {
    return this.fallback.authorize(request);
  }
}
