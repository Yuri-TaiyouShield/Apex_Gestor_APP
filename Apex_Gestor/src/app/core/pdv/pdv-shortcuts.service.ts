import { Injectable, signal } from '@angular/core';

export type PdvShortcutAction =
  | 'HELP'
  | 'FOCUS_BARCODE'
  | 'SELECT_CLIENT'
  | 'EDIT_QTY'
  | 'APPLY_DISCOUNT'
  | 'PAYMENT_SPLIT'
  | 'FINALIZE_SALE'
  | 'CASHIER_DRAWER'
  | 'REPRINT_RECEIPT'
  | 'CANCEL_SALE'
  | 'ESCAPE';

export interface PdvShortcutDefinition {
  keyLabel: string;
  action: PdvShortcutAction;
  description: string;
  context: 'PDV' | 'CAIXA' | 'AMBOS';
}

export interface ParsedBarcodeQuantityInput {
  quantity: number;
  code: string;
  hasExplicitQuantity: boolean;
}

export const PDV_SHORTCUT_DEFINITIONS: ReadonlyArray<PdvShortcutDefinition> = [
  { keyLabel: 'F1', action: 'HELP', description: 'Abrir/fechar ajuda de atalhos', context: 'AMBOS' },
  { keyLabel: 'F2', action: 'FOCUS_BARCODE', description: 'Focar busca / código de barras (suporta qtd*código, ex: 2.5*789...)', context: 'PDV' },
  { keyLabel: 'F3', action: 'SELECT_CLIENT', description: 'Selecionar ou filtrar cliente', context: 'PDV' },
  { keyLabel: 'F4', action: 'EDIT_QTY', description: 'Editar quantidade do último item', context: 'PDV' },
  { keyLabel: 'F6', action: 'APPLY_DISCOUNT', description: 'Aplicar desconto autorizado', context: 'PDV' },
  { keyLabel: 'F7', action: 'PAYMENT_SPLIT', description: 'Pagamento / dividir formas (Split)', context: 'AMBOS' },
  { keyLabel: 'F8', action: 'FINALIZE_SALE', description: 'Finalizar / enviar venda (com confirmação)', context: 'AMBOS' },
  { keyLabel: 'F9', action: 'CASHIER_DRAWER', description: 'Caixa / abrir gaveta de dinheiro', context: 'AMBOS' },
  { keyLabel: 'F10', action: 'REPRINT_RECEIPT', description: 'Reimprimir último recibo / cupom', context: 'AMBOS' },
  { keyLabel: 'Alt+Backspace', action: 'CANCEL_SALE', description: 'Limpar rascunho / cancelar com confirmação', context: 'AMBOS' }
];

/**
 * Analisa entrada rapida de codigo de barras no PDV com multiplicador opcional (`2.5*789123...` ou `3x789123...`).
 */
export function parseQtyBarcodeInput(raw: string): ParsedBarcodeQuantityInput | null {
  const trimmed = String(raw || '').trim();
  if (!trimmed) {
    return null;
  }
  const match = /^(\d+(?:[.,]\d{1,4})?)\s*[*xX]\s*(.+)$/.exec(trimmed);
  if (match) {
    const qty = Number(match[1].replace(',', '.'));
    const code = match[2].trim();
    if (!Number.isFinite(qty) || qty <= 0 || !code) {
      return null;
    }
    return {
      quantity: Number(qty.toFixed(4)),
      code,
      hasExplicitQuantity: true
    };
  }
  return {
    quantity: 1,
    code: trimmed,
    hasExplicitQuantity: false
  };
}

@Injectable({ providedIn: 'root' })
export class PdvShortcutsService {
  readonly helpOpen = signal(false);
  readonly definitions = PDV_SHORTCUT_DEFINITIONS;

  toggleHelp(): boolean {
    const next = !this.helpOpen();
    this.helpOpen.set(next);
    return next;
  }

  closeHelp(): void {
    this.helpOpen.set(false);
  }

  /**
   * Resolve um evento de teclado respeitando foco e evitando colisoes com atalhos nativos do SO/navegador (F5, F11, F12, Ctrl+R, etc.).
   * Retorna a acao mapeada e chama `preventDefault()` apenas quando a acao pertence ao PDV/Caixa.
   */
  resolveAction(
    event: Pick<KeyboardEvent, 'key' | 'altKey' | 'ctrlKey' | 'metaKey' | 'shiftKey' | 'target' | 'preventDefault'>,
    options: { hasOpenModal?: boolean } = {}
  ): PdvShortcutAction | null {
    const key = event.key;

    if (key === 'Escape') {
      if (this.helpOpen()) {
        event.preventDefault();
        this.helpOpen.set(false);
        return 'ESCAPE';
      }
      return 'ESCAPE';
    }

    // Never intercept browser reload/devtools/fullscreen or clipboard/tab shortcuts.
    if (key === 'F5' || key === 'F11' || key === 'F12' || event.ctrlKey || event.metaKey) {
      return null;
    }

    if (options.hasOpenModal && key !== 'F1') {
      return null;
    }

    if (event.altKey && !event.shiftKey && key === 'Backspace') {
      event.preventDefault();
      return 'CANCEL_SALE';
    }

    if (event.altKey || event.shiftKey) {
      return null;
    }

    const functionMap: Record<string, PdvShortcutAction> = {
      F1: 'HELP',
      F2: 'FOCUS_BARCODE',
      F3: 'SELECT_CLIENT',
      F4: 'EDIT_QTY',
      F6: 'APPLY_DISCOUNT',
      F7: 'PAYMENT_SPLIT',
      F8: 'FINALIZE_SALE',
      F9: 'CASHIER_DRAWER',
      F10: 'REPRINT_RECEIPT'
    };

    const action = functionMap[key] ?? null;
    if (!action) {
      return null;
    }

    // Allow F-keys inside inputs ONLY for PDV navigation/actions (they do not type characters into inputs).
    if (this.isMultilineTextarea(event.target) && action === 'EDIT_QTY') {
      return null;
    }

    event.preventDefault();
    return action;
  }

  isEditableTarget(target: EventTarget | null): boolean {
    if (!(target instanceof HTMLElement)) {
      return false;
    }
    const tag = target.tagName.toLowerCase();
    return tag === 'input' || tag === 'textarea' || tag === 'select' || target.isContentEditable;
  }

  private isMultilineTextarea(target: EventTarget | null): boolean {
    return target instanceof HTMLElement && target.tagName.toLowerCase() === 'textarea';
  }
}
