import { TestBed } from '@angular/core/testing';

import { WebSerialHardwareAdapter } from './hardware-adapters';
import { HardwareManagerService } from './hardware-manager.service';

describe('HardwareManagerService', () => {
  let originalSerial: unknown;

  beforeEach(() => {
    originalSerial = Object.getOwnPropertyDescriptor(navigator, 'serial');
    delete window.apexDesktop;
    TestBed.configureTestingModule({ providers: [HardwareManagerService] });
  });

  afterEach(() => {
    delete window.apexDesktop;
    if (originalSerial) {
      Object.defineProperty(navigator, 'serial', originalSerial as PropertyDescriptor);
    } else {
      try {
        delete (navigator as unknown as { serial?: unknown }).serial;
      } catch {
        // ignore non-configurable navigator.serial in some browsers
      }
    }
  });

  it('supports simulator mode, reprinting, barcode, scale, and TEF delegation', async () => {
    const manager = TestBed.inject(HardwareManagerService);
    await manager.probeAll();
    expect(manager.activeMode()).toBe('simulation');
    expect(manager.devices().length).toBeGreaterThan(0);

    expect(await manager.reprintLastReceipt()).toBeNull();

    const parsed = manager.parseBarcode('7891000100103');
    expect(parsed.format).toBe('EAN13');

    const weight = await manager.readScaleWeight({ simulatedWeightKg: 2.5 });
    expect(weight.ok).toBeTrue();
    expect(weight.weightKg).toBe(2.5);

    const frame = manager.parseScaleFrame('ST,GS,+001.200kg', 'toledo');
    expect(frame.weightKg).toBe(1.2);

    const tef = await manager.authorizeTef({ amount: 100, installments: 2, paymentType: 'CREDIT', orderReference: 'ORD-1' });
    expect(tef.approved).toBeFalse();

    const printed = await manager.printReceipt({
      header: { companyName: 'Loja A', title: 'RECIBO' },
      items: [{ name: 'Prod 1', quantity: 1, unitPrice: 10, total: 10 }],
      total: 10,
      payments: [{ method: 'PIX', amount: 10 }]
    });
    expect(printed.ok).toBeTrue();
    expect(manager.lastReceiptPreview()).toContain('Loja A');

    const reprinted = await manager.reprintLastReceipt();
    expect(reprinted?.ok).toBeTrue();

    manager.useSimulator();
    expect(manager.activeMode()).toBe('simulation');
    expect(manager.lastError()).toBeNull();
  });

  it('handles Electron error responses and fallback on cash drawer rejection', async () => {
    window.apexDesktop = {
      isDesktop: true,
      hardware: {
        probe: () => Promise.resolve({
          checkedAt: 1000,
          checks: {
            printer: { status: 'disconnected', reachable: false, detail: 'Sem porta' },
            cashDrawer: { status: 'simulation', reachable: false, detail: 'Sim' },
            scale: { status: 'connected', reachable: true, detail: 'OK' }
          }
        }),
        printReceipt: () => Promise.resolve({ ok: false, mode: 'electron', bytesWritten: 0, previewText: 'err', timestamp: 1, error: 'Sem papel' } as never),
        openCashDrawer: () => Promise.reject(new Error('Gaveta falhou')),
        readScaleWeight: () => Promise.resolve({ ok: true, mode: 'tcp', protocol: 'toledo', weightKg: 1.5, weightGrams: 1500, stable: true, unit: 'kg', raw: '1.5', timestamp: 1 }),
        parseBarcode: () => Promise.resolve({ ok: true, raw: '123' })
      }
    };

    const manager = new HardwareManagerService();
    const devs = await manager.probeAll();
    expect(devs.find((d) => d.device === 'printer')?.state).toBe('disconnected');

    const printRes = await manager.printReceipt({
      header: { companyName: 'Loja B', title: 'CUPOM' },
      items: [{ name: 'Item', quantity: 1, unitPrice: 5, total: 5 }],
      total: 5,
      payments: []
    });
    expect(printRes.ok).toBeFalse();

    const drawer = await manager.openCashDrawer(0);
    expect(drawer.ok).toBeTrue();
    expect(manager.lastError()).toBe('Gaveta falhou');

    // Rejection in printReceipt falls back to simulator and sets lastError
    window.apexDesktop.hardware!.printReceipt = () => Promise.reject(new Error('Sem papel'));
    const fallbackPrint = await manager.printReceipt({
      header: { companyName: 'Loja B', title: 'CUPOM' },
      items: [{ name: 'Item', quantity: 1, unitPrice: 5, total: 5 }],
      total: 5,
      payments: []
    });
    expect(fallbackPrint.ok).toBeTrue();
    expect(manager.lastError()).toBe('Sem papel');
  });

  it('connects WebSerial printer & scale and recovers connections cleanly', async () => {
    const fakePort = {
      readable: new ReadableStream({
        start(controller) {
          controller.enqueue(new TextEncoder().encode('ST,GS,+003.100kg'));
          controller.close();
        }
      }),
      writable: new WritableStream({
        write() {
          return Promise.resolve();
        }
      }),
      open: jasmine.createSpy('open').and.resolveTo(undefined),
      close: jasmine.createSpy('close').and.resolveTo(undefined)
    };

    Object.defineProperty(navigator, 'serial', {
      configurable: true,
      value: { requestPort: jasmine.createSpy('requestPort').and.resolveTo(fakePort) }
    });

    const manager = new HardwareManagerService();
    expect(manager.supportsWebSerial()).toBe(WebSerialHardwareAdapter.isSupported());

    await manager.enableWebSerialPrinter();
    expect(manager.activeMode()).toBe('web-serial');

    await manager.enableWebSerialScale();
    const reading = await manager.readScaleWeight();
    expect(reading.ok).toBeTrue();
    expect(reading.weightKg).toBe(3.1);

    const recovered = await manager.recoverConnections();
    expect(fakePort.close).toHaveBeenCalled();
    expect(recovered.length).toBeGreaterThan(0);
  });
});
