import {
  formatCep,
  formatCpfCnpj,
  formatCurrencyBrl,
  formatDateBr,
  formatDecimalBr,
  formatPercentBr,
  formatPhoneBr,
  formatQuantity
} from './formatters';

describe('formatters (pt-BR)', () => {
  it('formata valores monetários em BRL e decimais com vírgula', () => {
    expect(formatCurrencyBrl(1234.56).replace(/\s+/g, ' ')).toBe('R$ 1.234,56');
    expect(formatCurrencyBrl(null).replace(/\s+/g, ' ')).toBe('R$ 0,00');
    expect(formatDecimalBr(12.345, 2, 2)).toBe('12,35');
  });

  it('formata quantidades fracionadas até 4 casas decimais com unidade', () => {
    expect(formatQuantity(1.5, { unit: 'KG', minDecimals: 2, maxDecimals: 4 })).toBe('1,50 KG');
    expect(formatQuantity(2.3456, { unit: 'L', minDecimals: 0, maxDecimals: 4 })).toBe('2,3456 L');
    expect(formatQuantity(10, { unit: 'UN', minDecimals: 0, maxDecimals: 4 })).toBe('10 UN');
    expect(formatQuantity(null)).toBe('-');
  });

  it('formata percentuais e datas ISO no padrão brasileiro', () => {
    expect(formatPercentBr(15.5)).toBe('15,50%');
    expect(formatPercentBr(0.25, { isRatio: true })).toBe('25,00%');
    expect(formatDateBr('2026-04-15')).toBe('15/04/2026');
  });

  it('formata CPF, CNPJ, CEP e telefone preservando máscaras LGPD', () => {
    expect(formatCpfCnpj('12345678909')).toBe('123.456.789-09');
    expect(formatCpfCnpj('12345678000195')).toBe('12.345.678/0001-95');
    expect(formatCpfCnpj('***.***.***-09')).toBe('***.***.***-09');
    expect(formatCep('70070100')).toBe('70070-100');
    expect(formatPhoneBr('61999998888')).toBe('(61) 99999-8888');
    expect(formatPhoneBr('6133334444')).toBe('(61) 3333-4444');
  });
});
