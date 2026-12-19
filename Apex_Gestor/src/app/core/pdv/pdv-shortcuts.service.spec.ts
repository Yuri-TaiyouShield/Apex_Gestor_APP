import { PdvShortcutsService, parseQtyBarcodeInput } from './pdv-shortcuts.service';

describe('PdvShortcutsService', () => {
  let service: PdvShortcutsService;

  beforeEach(() => {
    service = new PdvShortcutsService();
  });

  function fakeKeyEvent(
    key: string,
    mods: { altKey?: boolean; ctrlKey?: boolean; metaKey?: boolean; shiftKey?: boolean; target?: EventTarget | null } = {}
  ) {
    const preventDefault = jasmine.createSpy('preventDefault');
    return {
      key,
      altKey: Boolean(mods.altKey),
      ctrlKey: Boolean(mods.ctrlKey),
      metaKey: Boolean(mods.metaKey),
      shiftKey: Boolean(mods.shiftKey),
      target: mods.target ?? null,
      preventDefault
    };
  }

  it('maps PDV function keys and avoids browser/OS reserved keys (F5, F11, F12, Ctrl+*)', () => {
    const f1 = fakeKeyEvent('F1');
    expect(service.resolveAction(f1)).toBe('HELP');
    expect(f1.preventDefault).toHaveBeenCalled();

    const f2 = fakeKeyEvent('F2');
    expect(service.resolveAction(f2)).toBe('FOCUS_BARCODE');
    expect(f2.preventDefault).toHaveBeenCalled();

    expect(service.resolveAction(fakeKeyEvent('F3'))).toBe('SELECT_CLIENT');
    expect(service.resolveAction(fakeKeyEvent('F4'))).toBe('EDIT_QTY');
    expect(service.resolveAction(fakeKeyEvent('F6'))).toBe('APPLY_DISCOUNT');
    expect(service.resolveAction(fakeKeyEvent('F7'))).toBe('PAYMENT_SPLIT');
    expect(service.resolveAction(fakeKeyEvent('F8'))).toBe('FINALIZE_SALE');
    expect(service.resolveAction(fakeKeyEvent('F9'))).toBe('CASHIER_DRAWER');
    expect(service.resolveAction(fakeKeyEvent('F10'))).toBe('REPRINT_RECEIPT');
    expect(service.resolveAction(fakeKeyEvent('Backspace', { altKey: true }))).toBe('CANCEL_SALE');

    for (const reserved of ['F5', 'F11', 'F12']) {
      const ev = fakeKeyEvent(reserved);
      expect(service.resolveAction(ev)).toBeNull();
      expect(ev.preventDefault).not.toHaveBeenCalled();
    }

    const ctrlB = fakeKeyEvent('b', { ctrlKey: true });
    expect(service.resolveAction(ctrlB)).toBeNull();
    expect(ctrlB.preventDefault).not.toHaveBeenCalled();
  });

  it('parses qty*barcode syntax including fractional decimals', () => {
    expect(parseQtyBarcodeInput('2.5*7891234567890')).toEqual({
      quantity: 2.5,
      code: '7891234567890',
      hasExplicitQuantity: true
    });
    expect(parseQtyBarcodeInput('3,250xPROD-99')).toEqual({
      quantity: 3.25,
      code: 'PROD-99',
      hasExplicitQuantity: true
    });
    expect(parseQtyBarcodeInput('7891234567890')).toEqual({
      quantity: 1,
      code: '7891234567890',
      hasExplicitQuantity: false
    });
    expect(parseQtyBarcodeInput('0*7891234567890')).toBeNull();
    expect(parseQtyBarcodeInput('   ')).toBeNull();
  });
});
