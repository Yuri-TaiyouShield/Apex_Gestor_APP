import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { addIcons } from 'ionicons';
import { cashOutline, receiptOutline, syncOutline, warningOutline } from 'ionicons/icons';

import { HardwareManagerService } from '../../core/hardware/hardware-manager.service';
import { HardwareDeviceStatus, PrintExecutionResult, ScaleReadingResult } from '../../core/hardware/hardware.ports';
import { ToastService } from '../../core/ui/toast.service';
import { PdvHardwarePanelComponent } from './pdv-hardware-panel.component';

describe('PdvHardwarePanelComponent', () => {
  let hwSpy: jasmine.SpyObj<HardwareManagerService> & {
    activeMode: ReturnType<typeof signal<'simulation' | 'electron' | 'web-serial'>>;
    devices: ReturnType<typeof signal<HardwareDeviceStatus[]>>;
    lastReceiptPreview: ReturnType<typeof signal<string>>;
    lastPrintedDoc: ReturnType<typeof signal<{ header: { companyName: string; title: string }; items: []; total: number; payments: [] } | null>>;
    lastError: ReturnType<typeof signal<string | null>>;
  };
  let toastSpy: jasmine.SpyObj<ToastService>;

  beforeEach(() => {
    addIcons({
      'sync-outline': syncOutline,
      'cash-outline': cashOutline,
      'receipt-outline': receiptOutline,
      'warning-outline': warningOutline
    });

    const mockHw = jasmine.createSpyObj<HardwareManagerService>('HardwareManagerService', [
      'probeAll',
      'recoverConnections',
      'openCashDrawer',
      'reprintLastReceipt',
      'readScaleWeight',
      'supportsWebSerial',
      'enableWebSerialPrinter',
      'enableWebSerialScale'
    ]);
    mockHw.probeAll.and.resolveTo([]);
    mockHw.recoverConnections.and.resolveTo([]);
    mockHw.openCashDrawer.and.resolveTo({ ok: true, simulated: true, mode: 'simulation', commandHex: '1b700019fa', timestamp: 1 });
    mockHw.reprintLastReceipt.and.resolveTo({
      ok: true,
      simulated: true,
      mode: 'simulation',
      bytesWritten: 10,
      previewText: 'CUPOM TESTE',
      timestamp: 1
    } as PrintExecutionResult);
    mockHw.readScaleWeight.and.resolveTo({
      ok: true,
      simulated: true,
      mode: 'simulation',
      protocol: 'toledo',
      weightKg: 1.75,
      weightGrams: 1750,
      stable: true,
      unit: 'kg',
      raw: '1.750',
      timestamp: 1
    } as ScaleReadingResult);
    mockHw.supportsWebSerial.and.returnValue(true);
    mockHw.enableWebSerialPrinter.and.resolveTo(undefined);
    mockHw.enableWebSerialScale.and.resolveTo(undefined);

    hwSpy = Object.assign(mockHw, {
      activeMode: signal<'simulation' | 'electron' | 'web-serial'>('simulation'),
      devices: signal<HardwareDeviceStatus[]>([
        { device: 'printer', label: 'Impressora', mode: 'simulation', state: 'simulation', simulated: true, detail: 'Simulador', checkedAt: 1 }
      ]),
      lastReceiptPreview: signal('PREVIEW ESC/POS'),
      lastPrintedDoc: signal<{ header: { companyName: string; title: string }; items: []; total: number; payments: [] } | null>({
        header: { companyName: 'Loja', title: 'Cupom' },
        items: [],
        total: 0,
        payments: []
      }),
      lastError: signal<string | null>('Erro de porta')
    });

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);

    TestBed.configureTestingModule({
      imports: [PdvHardwarePanelComponent],
      providers: [
        { provide: HardwareManagerService, useValue: hwSpy },
        { provide: ToastService, useValue: toastSpy }
      ]
    });
  });

  it('probes, recovers, opens drawer, reprints, reads scale (ok and error), and connects WebSerial', async () => {
    const fixture = TestBed.createComponent(PdvHardwarePanelComponent);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    const captured: number[] = [];
    cmp.scaleWeightCaptured.subscribe((w) => captured.push(w));

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Erro de porta');

    cmp.expanded.set(true);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('PREVIEW ESC/POS');

    await cmp.probe();
    expect(hwSpy.probeAll).toHaveBeenCalled();

    await cmp.recover();
    expect(hwSpy.recoverConnections).toHaveBeenCalled();

    await cmp.openDrawer();
    expect(toastSpy.success).toHaveBeenCalledWith(jasmine.stringMatching(/simulador/i));

    hwSpy.openCashDrawer.and.resolveTo({ ok: true, simulated: false, mode: 'electron', commandHex: '1b700019fa', timestamp: 1 });
    await cmp.openDrawer();
    expect(toastSpy.success).toHaveBeenCalledWith('Gaveta de dinheiro aberta.');

    await cmp.reprint();
    expect(toastSpy.success).toHaveBeenCalledWith('Recibo reimpresso (simulador ESC/POS).');

    hwSpy.reprintLastReceipt.and.resolveTo({ ok: true, simulated: false, mode: 'electron', bytesWritten: 10, previewText: 'OK', rawBytes: new Uint8Array(), timestamp: 1 });
    await cmp.reprint();
    expect(toastSpy.success).toHaveBeenCalledWith('Recibo enviado para impressora.');

    await cmp.readScale();
    expect(captured).toEqual([1.75]);
    expect(cmp.lastWeightText()).toContain('1.750 kg');

    hwSpy.readScaleWeight.and.resolveTo({
      ok: false,
      simulated: false,
      mode: 'web-serial',
      protocol: 'toledo',
      weightKg: 0,
      weightGrams: 0,
      stable: false,
      unit: 'kg',
      raw: '',
      timestamp: 1,
      error: 'OVERLOAD'
    });
    await cmp.readScale();
    expect(cmp.lastWeightText()).toContain('OVERLOAD');

    await cmp.connectPrinter();
    expect(toastSpy.success).toHaveBeenCalledWith('Impressora serial conectada.');
    hwSpy.enableWebSerialPrinter.and.rejectWith(new Error('Porta ocupada'));
    await cmp.connectPrinter();
    expect(toastSpy.danger).toHaveBeenCalledWith('Porta ocupada');

    await cmp.connectScale();
    expect(toastSpy.success).toHaveBeenCalledWith('Balança serial conectada.');
    hwSpy.enableWebSerialScale.and.rejectWith('fail');
    await cmp.connectScale();
    expect(toastSpy.danger).toHaveBeenCalledWith('Não foi possível conectar a balança.');
  });
});
