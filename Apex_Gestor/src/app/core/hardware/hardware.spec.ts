import { EscPosEncoder } from './esc-pos.encoder';
import { ElectronHardwareAdapter, SimulatedHardwareAdapter, WebSerialHardwareAdapter } from './hardware-adapters';
import { HardwareManagerService } from './hardware-manager.service';
import { parseEan13ScaleBarcode, parseScaleSerialFrame, validateEan13CheckDigit } from './hardware-parsers';

describe('Hardware Abstraction Layer (ESC/POS, Barcode, Scales, Adapters)', () => {
  afterEach(() => {
    delete window.apexDesktop;
  });

  it('EscPosEncoder builds valid ESC/POS init, bold, double-height, QR code, partial cut, and drawer pulse', () => {
    const result = EscPosEncoder.buildReceipt({
      header: {
        companyName: 'Apex Mercado Ltda',
        cnpj: '99.999.999/0001-99',
        title: 'COMPROVANTE NAO FISCAL',
        documentNumber: 'ORC-0001',
        issuedAt: '06/12/2026 15:00',
        sellerName: 'Carlos'
      },
      clientName: 'Cliente Alfa',
      clientDocument: '12.345.678/0001-99',
      validUntil: '31/12/2026',
      secondCopy: true,
      fiscalNotice: 'DOCUMENTO SEM VALOR FISCAL',
      observations: 'Entregar na obra',
      items: [
        { name: 'Picanha Kg', quantity: 1.25, unit: 'KG', unitPrice: 80, discount: 5, total: 95 }
      ],
      subtotal: 100,
      discount: 10,
      total: 90,
      payments: [{ method: 'Dinheiro', amount: 100 }],
      change: 10,
      qrCodeData: 'https://apexgestor.local/recibo/123',
      footer: 'Obrigado pela preferencia',
      cut: true,
      openDrawer: true
    });

    // ESC @ (0x1b 0x40) at start
    expect(result.bytes[0]).toBe(0x1b);
    expect(result.bytes[1]).toBe(0x40);
    // Contains GS V B 0x00 partial cut and ESC p drawer pulse
    const hex = Array.from(result.bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    expect(hex).toContain('1d564200');
    expect(hex).toContain('1b700019fa');
    expect(hex).toContain('1d286b'); // QR code GS ( k
    expect(result.previewText).toContain('Apex Mercado Ltda');
    expect(result.previewText).toContain('*** 2a VIA ***');
    expect(result.previewText).toContain('ORC-0001');
    expect(result.previewText).toContain('Cliente Alfa');
    expect(result.previewText).toContain('COMPROVANTE NAO FISCAL');
    expect(result.previewText).toContain('[QR: https://apexgestor.local/recibo/123]');
  });

  it('BarcodeScannerPort parses standard EAN-13 and Brazilian variable-weight scale barcode 2CCCCCWWWWWD', () => {
    // 2 + 00123 (5-digit PLU) + 01250 (1.250 kg) + check digit
    const base12 = '200123001250';
    let sum = 0;
    for (let i = 0; i < 12; i++) {
      sum += Number(base12[i]) * (i % 2 === 0 ? 1 : 3);
    }
    const checkDigit = (10 - (sum % 10)) % 10;
    const scaleEan = `${base12}${checkDigit}`;

    expect(validateEan13CheckDigit(scaleEan)).toBeTrue();

    const parsedWeight = parseEan13ScaleBarcode(scaleEan, { scaleCodeLength: 5, scaleMode: 'weight' });
    expect(parsedWeight.ok).toBeTrue();
    expect(parsedWeight.format).toBe('EAN13_SCALE');
    expect(parsedWeight.validCheckDigit).toBeTrue();
    expect(parsedWeight.isScaleLabel).toBeTrue();
    expect(parsedWeight.productCode).toBe('00123');
    expect(parsedWeight.weightKg).toBe(1.25);

    const parsedStd = parseEan13ScaleBarcode('7891000100103');
    expect(parsedStd.format).toBe('EAN13');
    expect(parsedStd.isScaleLabel).toBeFalse();
  });

  it('ElectronicScalePort parses Toledo Prix, Filizola, Urano frames and rejects unstable/overload', () => {
    const toledo = parseScaleSerialFrame('ST,GS,+002.450kg', 'toledo');
    expect(toledo.ok).toBeTrue();
    expect(toledo.protocol).toBe('toledo');
    expect(toledo.weightKg).toBe(2.45);
    expect(toledo.weightGrams).toBe(2450);
    expect(toledo.stable).toBeTrue();

    const filizola = parseScaleSerialFrame('\x0201375\x03', 'auto');
    expect(filizola.ok).toBeTrue();
    expect(filizola.protocol).toBe('filizola');
    expect(filizola.weightKg).toBe(1.375);

    const urano = parseScaleSerialFrame('*000,820', 'auto');
    expect(urano.ok).toBeTrue();
    expect(urano.protocol).toBe('urano');
    expect(urano.weightKg).toBe(0.82);

    const overload = parseScaleSerialFrame('IIIII', 'toledo');
    expect(overload.ok).toBeFalse();
    expect(overload.error).toBe('UNSTABLE_OR_OVERLOAD');

    const empty = parseScaleSerialFrame('   ');
    expect(empty.ok).toBeFalse();
    expect(empty.error).toBe('EMPTY_FRAME');
  });

  it('SimulatedHardwareAdapter clearly labels simulation mode and HardwareManagerService recovers from disconnects', async () => {
    const sim = new SimulatedHardwareAdapter();
    const statuses = await sim.probe();
    expect(statuses.find((s) => s.device === 'printer')?.simulated).toBeTrue();
    expect(statuses.find((s) => s.device === 'scale')?.simulated).toBeTrue();

    const drawer = await sim.openDrawer();
    expect(drawer.ok).toBeTrue();
    expect(drawer.simulated).toBeTrue();
    expect(drawer.commandHex).toBe('1b700019fa');

    const tef = await sim.authorize({ amount: 50, installments: 1, paymentType: 'CREDIT', orderReference: 'V-1' });
    expect(tef.approved).toBeFalse();
    expect(tef.simulated).toBeTrue();
    expect(tef.requiresOnlineConnection).toBeTrue();

    // HardwareManagerService falls back safely on Electron IPC failure.
    window.apexDesktop = {
      isDesktop: true,
      hardware: {
        probe: () => Promise.reject(new Error('Porta desconectada')),
        printReceipt: () => Promise.reject(new Error('Impressora offline')),
        openCashDrawer: () => Promise.reject(new Error('Gaveta offline')),
        readScaleWeight: () => Promise.reject(new Error('Balanca offline')),
        parseBarcode: () => Promise.resolve({ ok: true, raw: '123' })
      }
    };

    const manager = new HardwareManagerService();
    const probed = await manager.probeAll();
    expect(manager.activeMode()).toBe('simulation');
    expect(probed.length).toBeGreaterThan(0);

    const printed = await manager.printReceipt({
      header: { companyName: 'Loja Teste', title: 'RECIBO' },
      items: [{ name: 'Item A', quantity: 1, unitPrice: 10, total: 10 }],
      total: 10,
      payments: [{ method: 'Dinheiro', amount: 10 }]
    });
    expect(printed.ok).toBeTrue();
    expect(printed.simulated).toBeTrue();
    expect(WebSerialHardwareAdapter.isSupported()).toEqual(jasmine.any(Boolean));
  });

  it('covers barcode/scale parser edge cases and EscPosEncoder variants', () => {
    expect(validateEan13CheckDigit('123')).toBeFalse();
    expect(validateEan13CheckDigit('7891000100109')).toBeFalse();

    expect(parseEan13ScaleBarcode('   ').error).toBe('EMPTY_BARCODE');

    const priceEan = parseEan13ScaleBarcode('2004560199907', { scaleCodeLength: 5, scaleMode: 'price' });
    expect(priceEan.format).toBe('EAN13_SCALE');
    expect(priceEan.productCode).toBe('00456');
    expect(priceEan.totalPrice).toBe(199.9);
    expect(priceEan.weightKg).toBeNull();

    expect(parseEan13ScaleBarcode('78912345').format).toBe('EAN8');
    expect(parseEan13ScaleBarcode('PROD-ABC-99').format).toBe('CODE128');

    expect(parseScaleSerialFrame('OVER', 'auto').error).toBe('UNSTABLE_OR_OVERLOAD');
    expect(parseScaleSerialFrame('TEXTO', 'toledo').error).toBe('UNPARSEABLE_FRAME');
    expect(parseScaleSerialFrame('ST,-2.000kg', 'urano').error).toBe('NEGATIVE_OR_INVALID_WEIGHT');

    const unstableGrams = parseScaleSerialFrame('US 500 g', 'toledo', 'electron');
    expect(unstableGrams.ok).toBeTrue();
    expect(unstableGrams.stable).toBeFalse();
    expect(unstableGrams.weightKg).toBe(0.5);
    expect(unstableGrams.simulated).toBeFalse();

    const decGrams = parseScaleSerialFrame('250.0 g', 'filizola', 'web-serial');
    expect(decGrams.weightKg).toBe(0.25);

    const enc = EscPosEncoder.buildReceipt({
      header: { companyName: 'Loja Minima', address: 'Rua 1, 100', title: 'TICKET' },
      items: [{ name: 'Produto com nome bem longo para testar quebra de coluna', quantity: 2, unitPrice: 15, discount: 2, total: 28 }],
      total: 28,
      payments: [{ method: 'Cartao', amount: 28 }],
      qrCodeData: '   ',
      cut: false,
      openDrawer: false
    });
    expect(enc.previewText).toContain('Rua 1, 100');
    expect(enc.previewText).not.toContain('[QR:');
  });

  it('covers ElectronHardwareAdapter and WebSerialHardwareAdapter full lifecycles', async () => {
    const elec = new ElectronHardwareAdapter();
    expect(() => elec.parseBarcode('7891000100103')).not.toThrow();
    expect(elec.parseFrame('ST,GS,+001.000kg').weightKg).toBe(1);

    let errThrown = false;
    try {
      await elec.probe();
    } catch {
      errThrown = true;
    }
    expect(errThrown).toBeTrue();

    window.apexDesktop = {
      isDesktop: true,
      hardware: {
        probe: () => Promise.resolve({
          checkedAt: 100,
          checks: {
            printer: { status: 'connected', reachable: true, detail: 'USB0' },
            cashDrawer: { status: 'simulation', reachable: false, detail: 'Sim' },
            scale: { status: 'error', reachable: false, detail: 'Timeout' }
          }
        }),
        printReceipt: () => Promise.resolve({ ok: true, mode: 'serial', bytesWritten: 64, previewText: '', rawBase64: '', timestamp: 123 }),
        openCashDrawer: () => Promise.resolve({ ok: true, mode: 'serial', commandHex: '1b700019fa', timestamp: 123 }),
        readScaleWeight: () => Promise.resolve({ ok: true, mode: 'tcp', protocol: 'urano', weightKg: 0.75, weightGrams: 750, stable: true, unit: 'kg', raw: '0.750', timestamp: 123 }),
        parseBarcode: () => Promise.resolve({ ok: true, raw: '123' })
      }
    };

    const probed = await elec.probe();
    expect(probed.find((d) => d.device === 'printer')?.state).toBe('connected');
    expect(probed.find((d) => d.device === 'scale')?.state).toBe('disconnected');

    const elecPrint = await elec.printReceipt({
      header: { companyName: 'Loja', title: 'REC' },
      items: [{ name: 'A', quantity: 1, unitPrice: 10, total: 10 }],
      total: 10,
      payments: []
    });
    expect(elecPrint.simulated).toBeFalse();
    expect((await elec.openDrawer(0)).simulated).toBeFalse();
    expect((await elec.readWeight({ protocol: 'urano' })).weightKg).toBe(0.75);
    expect((await elec.authorize({ amount: 20, installments: 1, paymentType: 'DEBIT', orderReference: '1' })).simulated).toBeTrue();

    // WebSerialHardwareAdapter fallback + connected + error branches
    const originalSerial = Object.getOwnPropertyDescriptor(navigator, 'serial');
    try {
      const ws = new WebSerialHardwareAdapter();
      expect((await ws.probe()).find((d) => d.device === 'printer')?.state).toBe('disconnected');
      expect((await ws.printReceipt({ header: { companyName: 'L', title: 'T' }, items: [], total: 0, payments: [] })).simulated).toBeTrue();
      expect((await ws.openDrawer()).simulated).toBeTrue();
      expect((await ws.readWeight({ simulatedWeightKg: 2 })).simulated).toBeTrue();
      expect(ws.parseBarcode('7891000100103').format).toBe('EAN13');
      expect(ws.parseFrame('1.234').mode).toBe('web-serial');
      expect((await ws.authorize({ amount: 10, installments: 1, paymentType: 'CREDIT', orderReference: '2' })).simulated).toBeTrue();

      let failWrite = false;
      let failRead = false;
      const fakePort = {
        readable: {
          getReader: () => ({
            read: () =>
              failRead
                ? Promise.reject(new Error('Read failure'))
                : Promise.resolve({ value: new TextEncoder().encode('ST,GS,+002.250kg'), done: false }),
            releaseLock: () => undefined
          })
        } as unknown as ReadableStream<Uint8Array>,
        writable: {
          getWriter: () => ({
            write: () => (failWrite ? Promise.reject(new Error('Write failure')) : Promise.resolve()),
            releaseLock: () => undefined
          })
        } as unknown as WritableStream<Uint8Array>,
        open: jasmine.createSpy('open').and.resolveTo(undefined),
        close: jasmine.createSpy('close').and.rejectWith(new Error('already closed'))
      };

      Object.defineProperty(navigator, 'serial', {
        configurable: true,
        value: { requestPort: () => Promise.resolve(fakePort) }
      });

      await ws.connectPrinter();
      await ws.connectScale();
      expect((await ws.probe()).find((d) => d.device === 'printer')?.state).toBe('connected');
      expect((await ws.printReceipt({ header: { companyName: 'L', title: 'T' }, items: [], total: 0, payments: [] })).mode).toBe('web-serial');
      expect((await ws.openDrawer()).mode).toBe('web-serial');
      expect((await ws.readWeight()).weightKg).toBe(2.25);

      failWrite = true;
      expect((await ws.printReceipt({ header: { companyName: 'L', title: 'T' }, items: [], total: 0, payments: [] })).ok).toBeFalse();
      await ws.connectPrinter();
      expect((await ws.openDrawer()).ok).toBeFalse();

      failRead = true;
      expect((await ws.readWeight()).ok).toBeFalse();

      await ws.disconnectAll();
    } finally {
      if (originalSerial) {
        Object.defineProperty(navigator, 'serial', originalSerial);
      } else {
        try {
          delete (navigator as unknown as { serial?: unknown }).serial;
        } catch {
          // ignore
        }
      }
    }
  });
});
