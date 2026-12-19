import {
  formatCep,
  formatCpfCnpj,
  formatCurrencyBrl,
  formatDateBr,
  formatDateTimeBr,
  formatDecimalBr,
  formatPercentBr,
  formatPhoneBr,
  formatQuantity
} from './formatters';

describe('formatters (pt-BR)', () => {
  it('formata valores monetários em BRL e decimais com vírgula e trata inválidos', () => {
    expect(formatCurrencyBrl(1234.56).replace(/\s+/g, ' ')).toBe('R$ 1.234,56');
    expect(formatCurrencyBrl('1234,56').replace(/\s+/g, ' ')).toBe('R$ 1.234,56');
    expect(formatCurrencyBrl(null).replace(/\s+/g, ' ')).toBe('R$ 0,00');
    expect(formatCurrencyBrl('', 'N/A')).toBe('N/A');
    expect(formatDecimalBr(12.345, 2, 2)).toBe('12,35');
    expect(formatDecimalBr('abc')).toBe('-');
    expect(formatDecimalBr(5, 10, 2)).toBe('5,000000');
  });

  it('formata quantidades fracionadas até 4 casas decimais com e sem unidade', () => {
    expect(formatQuantity(1.5, { unit: 'KG', minDecimals: 2, maxDecimals: 4 })).toBe('1,50 KG');
    expect(formatQuantity(2.3456, { unit: 'L', minDecimals: 0, maxDecimals: 4 })).toBe('2,3456 L');
    expect(formatQuantity(10, { unit: 'UN', minDecimals: 0, maxDecimals: 4 })).toBe('10 UN');
    expect(formatQuantity(3.25)).toBe('3,25');
    expect(formatQuantity(3.25, { unit: '   ' })).toBe('3,25');
    expect(formatQuantity(null)).toBe('-');
  });

  it('formata percentuais, datas e data-hora no padrão brasileiro com fallbacks', () => {
    expect(formatPercentBr(15.5)).toBe('15,50%');
    expect(formatPercentBr(0.25, { isRatio: true, minDecimals: 1, maxDecimals: 1 })).toBe('25,0%');
    expect(formatPercentBr(undefined)).toBe('-');

    expect(formatDateBr('2026-04-15')).toBe('15/04/2026');
    expect(formatDateBr(new Date(2026, 3, 15, 10, 0))).toBe('15/04/2026');
    expect(formatDateBr(new Date('invalid-date'), 'Sem data')).toBe('Sem data');
    expect(formatDateBr('   ', 'Vazio')).toBe('Vazio');
    expect(formatDateBr(null)).toBe('-');

    expect(formatDateTimeBr('2026-04-15T14:30:00')).toContain('15/04/2026');
    expect(formatDateTimeBr('not-a-date', 'Indisponível')).toBe('Indisponível');
    expect(formatDateTimeBr(undefined)).toBe('-');
  });

  it('formata CPF, CNPJ, CEP e telefone preservando máscaras LGPD e valores atípicos', () => {
    expect(formatCpfCnpj(null)).toBe('-');
    expect(formatCpfCnpj('12345678909')).toBe('123.456.789-09');
    expect(formatCpfCnpj('12345678000195')).toBe('12.345.678/0001-95');
    expect(formatCpfCnpj('***.***.***-09')).toBe('***.***.***-09');
    expect(formatCpfCnpj('999')).toBe('999');

    expect(formatCep(null)).toBe('-');
    expect(formatCep('70070100')).toBe('70070-100');
    expect(formatCep('700**-***')).toBe('700**-***');
    expect(formatCep('1234')).toBe('1234');

    expect(formatPhoneBr(null)).toBe('-');
    expect(formatPhoneBr('61999998888')).toBe('(61) 99999-8888');
    expect(formatPhoneBr('6133334444')).toBe('(61) 3333-4444');
    expect(formatPhoneBr('(**) ****-4444')).toBe('(**) ****-4444');
    expect(formatPhoneBr('123')).toBe('123');
  });
});
