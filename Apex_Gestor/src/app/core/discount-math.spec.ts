import {
  calculateItemDiscount,
  calculateSaleSummary,
  discountPercentFromValue,
  discountValueFromPercent,
  roundMoney
} from './discount-math';

describe('discount-math', () => {
  it('converte desconto percentual e valor monetario bidirecionalmente com precisao de centavos', () => {
    expect(discountValueFromPercent(200, 10)).toBe(20);
    expect(discountPercentFromValue(200, 20)).toBe(10);
    expect(discountValueFromPercent(99.99, 5)).toBe(5);
    expect(discountValueFromPercent(100, 150)).toBe(100);
    expect(discountPercentFromValue(0, 10)).toBe(0);
    expect(roundMoney(10.125)).toBe(10.13);
  });

  it('calcula desconto por item e desconto da venda sem bitributar nem gerar dupla contagem', () => {
    const itemCalc = calculateItemDiscount(100, 2, 'PERCENTUAL', 10, 0);
    expect(itemCalc.gross).toBe(200);
    expect(itemCalc.discountValue).toBe(20);
    expect(itemCalc.net).toBe(180);

    // Desconto da venda incide apenas sobre o subtotal liquido dos itens (180), nunca sobre 200
    const saleCalc = calculateSaleSummary(200, itemCalc.discountValue, 'VALOR', 0, 20);
    expect(saleCalc.itemsNetBeforeSaleDiscount).toBe(180);
    expect(saleCalc.saleDiscountValue).toBe(20);
    expect(saleCalc.totalDiscounts).toBe(40);
    expect(saleCalc.finalTotal).toBe(160);
    expect(saleCalc.effectivePercentOnGross).toBe(20);
    expect(saleCalc.requiresManagerOverride).toBeTrue();
  });

  it('nao exige alcada de gerente quando desconto efetivo fica dentro de 10% e R$ 50,00', () => {
    const saleCalc = calculateSaleSummary(300, 0, 'PERCENTUAL', 10, 0);
    expect(saleCalc.saleDiscountValue).toBe(30);
    expect(saleCalc.requiresManagerOverride).toBeFalse();
  });
});
