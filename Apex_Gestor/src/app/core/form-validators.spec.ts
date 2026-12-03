import { FormBuilder, Validators } from '@angular/forms';

import {
  applyServerFieldErrors,
  cepValidator,
  clearServerFieldErrors,
  cnpjValidator,
  cpfCnpjValidator,
  createAddressFormGroup,
  isValidCep,
  isValidCnpj,
  isValidCpf,
  isValidPhoneBr,
  minNumberValidator,
  phoneBrValidator,
  readControlError,
  strongPasswordValidator
} from './form-validators';

describe('form-validators', () => {
  const fb = new FormBuilder();

  it('valida senha forte conforme Politica UsuarioService e torna opcional na edicao', () => {
    let requirePwd = true;
    const ctrl = fb.nonNullable.control('', [strongPasswordValidator(() => requirePwd)]);

    expect(ctrl.valid).toBeFalse();
    ctrl.setValue('fraca');
    expect(ctrl.errors?.['weakPassword']).toBeDefined();

    ctrl.setValue('Apex@2026');
    expect(ctrl.valid).toBeTrue();

    requirePwd = false;
    ctrl.setValue('');
    ctrl.updateValueAndValidity();
    expect(ctrl.valid).toBeTrue();
  });

  it('valida CNPJ Mod-11, minimo numerico e obrigatoriedade de CEP em endereco secundario', () => {
    const cnpj = fb.nonNullable.control('1234', [cnpjValidator()]);
    expect(cnpj.errors?.['invalidDocument']).toBeDefined();
    cnpj.setValue('12.345.678/0001-99');
    expect(cnpj.errors?.['invalidDocument']).toBeDefined();
    cnpj.setValue('11.111.111/1111-11');
    expect(cnpj.errors?.['invalidDocument']).toBeDefined();
    cnpj.setValue('12.345.678/0001-95');
    expect(cnpj.valid).toBeTrue();

    const price = fb.nonNullable.control(0, [minNumberValidator(0.01, 'Preço deve ser maior que zero.')]);
    expect(readControlError(price, true)).toBe('Preço deve ser maior que zero.');

    const secondaryAddr = createAddressFormGroup(fb, { cidade: 'Brasília' }, false);
    secondaryAddr.updateValueAndValidity();
    expect(secondaryAddr.controls.cep.errors?.['requiredForAddress']).toBeDefined();
  });

  it('valida CPF e CNPJ pelo algoritmo Mod-11 rejeitando dígitos repetidos', () => {
    expect(isValidCpf('12345678909')).toBeTrue();
    expect(isValidCpf('52998224725')).toBeTrue();
    expect(isValidCpf('12345678901')).toBeFalse();
    expect(isValidCpf('00000000000')).toBeFalse();
    expect(isValidCpf('11111111111')).toBeFalse();

    expect(isValidCnpj('11.222.333/0001-81')).toBeTrue();
    expect(isValidCnpj('12.345.678/0001-95')).toBeTrue();
    expect(isValidCnpj('12.345.678/0001-99')).toBeFalse();
    expect(isValidCnpj('00000000000000')).toBeFalse();

    const cpfCtrl = fb.nonNullable.control('000.000.000-00', [cpfCnpjValidator(() => 1)]);
    expect(cpfCtrl.errors?.['invalidDocument']).toBeDefined();
    cpfCtrl.setValue('529.982.247-25');
    expect(cpfCtrl.valid).toBeTrue();
  });

  it('valida CEP e telefone brasileiro com DDD', () => {
    expect(isValidCep('70070-100')).toBeTrue();
    expect(isValidCep('70070100')).toBeTrue();
    expect(isValidCep('7007')).toBeFalse();

    const cepCtrl = fb.nonNullable.control('1234', [cepValidator(true)]);
    expect(cepCtrl.errors?.['invalidCep']).toBeDefined();
    cepCtrl.setValue('70070-100');
    expect(cepCtrl.valid).toBeTrue();

    expect(isValidPhoneBr('(61) 99999-8888')).toBeTrue();
    expect(isValidPhoneBr('(61) 3333-4444')).toBeTrue();
    expect(isValidPhoneBr('0012345678')).toBeFalse();
    expect(isValidPhoneBr('12345')).toBeFalse();

    const phoneCtrl = fb.nonNullable.control('123', [phoneBrValidator(true)]);
    expect(readControlError(phoneCtrl, true)).toContain('DDD');
    phoneCtrl.setValue('(11) 98765-4321');
    expect(phoneCtrl.valid).toBeTrue();
  });

  it('aplica e limpa erros do servidor nos controles pelo caminho normalizado', () => {
    const form = fb.group({
      nome: ['', Validators.required]
    });
    applyServerFieldErrors(form, { nome: 'Login indisponível' });
    expect(readControlError(form.controls.nome, true)).toBe('Login indisponível');

    clearServerFieldErrors(form);
    expect(form.controls.nome.errors?.['server']).toBeUndefined();
  });
});
