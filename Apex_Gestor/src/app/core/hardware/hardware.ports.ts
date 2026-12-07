import { formatCurrencyBrl, formatQuantity } from '../formatters';

export type HardwareConnectionState = 'connected' | 'simulation' | 'disconnected' | 'error';

export type HardwareTransportMode = 'electron' | 'web-serial' | 'simulation';

export interface HardwareDeviceStatus {
  device: 'printer' | 'cashDrawer' | 'barcodeScanner' | 'scale' | 'tefPinpad';
  label: string;
  mode: HardwareTransportMode;
  state: HardwareConnectionState;
  simulated: boolean;
  detail: string;
  checkedAt: number;
}

export interface ReceiptPrintItem {
  name: string;
  quantity: number;
  unit?: string;
  unitPrice: number;
  discount?: number;
  total: number;
}

export interface ReceiptPrintPayment {
  method: string;
  amount: number;
}

export interface ReceiptPrintDocument {
  header: {
    companyName: string;
    cnpj?: string;
    address?: string;
    title: string;
    documentNumber?: string;
    issuedAt?: string;
    sellerName?: string;
  };
  clientName?: string;
  clientDocument?: string;
  validUntil?: string;
  items: ReceiptPrintItem[];
  subtotal?: number;
  discount?: number;
  freight?: number;
  total: number;
  payments: ReceiptPrintPayment[];
  change?: number;
  observations?: string;
  secondCopy?: boolean;
  fiscalNotice?: string;
  qrCodeData?: string;
  footer?: string;
  columns?: number;
  cut?: boolean;
  openDrawer?: boolean;
}

export interface PrintExecutionResult {
  ok: boolean;
  simulated: boolean;
  mode: HardwareTransportMode;
  bytesWritten: number;
  previewText: string;
  rawBytes: Uint8Array;
  timestamp: number;
  error?: string;
}

export interface CashDrawerResult {
  ok: boolean;
  simulated: boolean;
  mode: HardwareTransportMode;
  commandHex: string;
  timestamp: number;
  error?: string;
}

export interface BarcodeScanResult {
  ok: boolean;
  format: 'EAN13_SCALE' | 'EAN13' | 'EAN8' | 'CODE128' | 'UNKNOWN';
  validCheckDigit: boolean;
  isScaleLabel: boolean;
  productCode?: string;
  weightKg?: number | null;
  totalPrice?: number | null;
  raw: string;
  error?: string;
}

export type ScaleProtocol = 'auto' | 'toledo' | 'filizola' | 'urano';

export interface ScaleReadingResult {
  ok: boolean;
  simulated: boolean;
  mode: HardwareTransportMode;
  protocol: string;
  weightKg: number;
  weightGrams: number;
  stable: boolean;
  unit: 'kg';
  raw: string;
  timestamp: number;
  error?: string;
}

export interface TefTransactionRequest {
  amount: number;
  installments: number;
  paymentType: 'CREDIT' | 'DEBIT' | 'PIX';
  orderReference: string;
}

export interface TefTransactionResult {
  approved: boolean;
  simulated: boolean;
  requiresOnlineConnection: boolean;
  nsu?: string;
  authorizationCode?: string;
  brand?: string;
  message: string;
}

export interface ThermalPrinterPort {
  printReceipt(doc: ReceiptPrintDocument): Promise<PrintExecutionResult>;
}

export interface CashDrawerPort {
  openDrawer(pin?: number): Promise<CashDrawerResult>;
}

export interface BarcodeScannerPort {
  parseBarcode(rawScan: string, options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }): BarcodeScanResult;
}

export interface ElectronicScalePort {
  readWeight(options?: { protocol?: ScaleProtocol; simulatedWeightKg?: number; simulatedRawFrame?: string }): Promise<ScaleReadingResult>;
  parseFrame(rawFrame: string, protocol?: ScaleProtocol): ScaleReadingResult;
}

export interface TefPinpadPort {
  authorize(request: TefTransactionRequest): Promise<TefTransactionResult>;
}

export function sanitizeEscPosText(value: unknown): string {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^\x20-\x7E\n\r\t]/g, ' ');
}

export function formatReceiptLineMoney(value: number): string {
  return formatCurrencyBrl(value).replace(/\u00a0/g, ' ');
}

export function formatReceiptQty(qty: number, unit?: string): string {
  return formatQuantity(qty, { minDecimals: Number.isInteger(qty) ? 0 : 3, maxDecimals: 3, unit });
}
