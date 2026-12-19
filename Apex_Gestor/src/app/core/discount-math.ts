import { DescontoTipo } from './models';

export const DISCOUNT_OVERRIDE_PERCENT_THRESHOLD = 10;
export const DISCOUNT_OVERRIDE_VALUE_THRESHOLD = 50;

export interface ItemDiscountSummary {
  gross: number;
  discountValue: number;
  discountPercent: number;
  net: number;
}

export interface SaleDiscountSummary {
  itemsGross: number;
  itemsNetBeforeSaleDiscount: number;
  itemDiscountsTotal: number;
  saleDiscountValue: number;
  saleDiscountPercent: number;
  totalDiscounts: number;
  finalTotal: number;
  effectivePercentOnGross: number;
  requiresManagerOverride: boolean;
}

export function roundMoney(value: number): number {
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return 0;
  }
  return Math.round((num + Number.EPSILON) * 100) / 100;
}

export function roundPercent(value: number): number {
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return 0;
  }
  return Math.round((num + Number.EPSILON) * 10000) / 10000;
}

export function discountValueFromPercent(base: number, percent: number): number {
  const safeBase = Math.max(0, roundMoney(base));
  if (safeBase <= 0) {
    return 0;
  }
  const safePct = Math.min(100, Math.max(0, Number(percent) || 0));
  return Math.min(safeBase, roundMoney((safeBase * safePct) / 100));
}

export function discountPercentFromValue(base: number, value: number): number {
  const safeBase = Math.max(0, roundMoney(base));
  if (safeBase <= 0) {
    return 0;
  }
  const safeVal = Math.min(safeBase, Math.max(0, roundMoney(value)));
  return Math.min(100, roundPercent((safeVal / safeBase) * 100));
}

export function calculateItemDiscount(
  unitPrice: number,
  quantity: number,
  discountType: DescontoTipo,
  percentInput: number,
  valueInput: number
): ItemDiscountSummary {
  const gross = roundMoney(Math.max(0, Number(unitPrice) || 0) * Math.max(0, Number(quantity) || 0));
  if (gross <= 0 || discountType === 'NENHUM') {
    return { gross, discountValue: 0, discountPercent: 0, net: gross };
  }

  let discountValue = 0;
  let discountPercent = 0;

  if (discountType === 'PERCENTUAL') {
    discountPercent = Math.min(100, Math.max(0, roundPercent(percentInput)));
    discountValue = discountValueFromPercent(gross, discountPercent);
  } else {
    discountValue = Math.min(gross, Math.max(0, roundMoney(valueInput)));
    discountPercent = discountPercentFromValue(gross, discountValue);
  }

  const net = roundMoney(Math.max(0, gross - discountValue));
  return { gross, discountValue, discountPercent, net };
}

export function calculateSaleSummary(
  itemsGrossInput: number,
  itemDiscountsTotalInput: number,
  saleDiscountType: DescontoTipo,
  salePercentInput: number,
  saleValueInput: number
): SaleDiscountSummary {
  const itemsGross = Math.max(0, roundMoney(itemsGrossInput));
  const itemDiscountsTotal = Math.min(itemsGross, Math.max(0, roundMoney(itemDiscountsTotalInput)));
  const itemsNetBeforeSaleDiscount = Math.max(0, roundMoney(itemsGross - itemDiscountsTotal));

  let saleDiscountValue = 0;
  let saleDiscountPercent = 0;

  if (itemsNetBeforeSaleDiscount > 0 && saleDiscountType !== 'NENHUM') {
    if (saleDiscountType === 'PERCENTUAL') {
      saleDiscountPercent = Math.min(100, Math.max(0, roundPercent(salePercentInput)));
      saleDiscountValue = discountValueFromPercent(itemsNetBeforeSaleDiscount, saleDiscountPercent);
    } else {
      saleDiscountValue = Math.min(itemsNetBeforeSaleDiscount, Math.max(0, roundMoney(saleValueInput)));
      saleDiscountPercent = discountPercentFromValue(itemsNetBeforeSaleDiscount, saleDiscountValue);
    }
  }

  const totalDiscounts = roundMoney(itemDiscountsTotal + saleDiscountValue);
  const finalTotal = Math.max(0, roundMoney(itemsNetBeforeSaleDiscount - saleDiscountValue));
  const effectivePercentOnGross = itemsGross > 0 ? discountPercentFromValue(itemsGross, totalDiscounts) : 0;
  const requiresManagerOverride =
    effectivePercentOnGross > DISCOUNT_OVERRIDE_PERCENT_THRESHOLD ||
    totalDiscounts > DISCOUNT_OVERRIDE_VALUE_THRESHOLD;

  return {
    itemsGross,
    itemsNetBeforeSaleDiscount,
    itemDiscountsTotal,
    saleDiscountValue,
    saleDiscountPercent,
    totalDiscounts,
    finalTotal,
    effectivePercentOnGross,
    requiresManagerOverride
  };
}
