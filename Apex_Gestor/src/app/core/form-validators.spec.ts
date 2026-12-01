import { FormBuilder, Validators } from '@angular/forms';

import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  cnpjValidator,
  createAddressFormGroup,
  minNumberValidator,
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

  it('valida CNPJ, minimo numerico e obrigatoriedade de CEP em endereco secundario', () => {
    const cnpj = fb.nonNullable.control('1234', [cnpjValidator()]);
    expect(cnpj.errors?.['invalidDocument']).toBeDefined();
    cnpj.setValue('12.345.678/0001-99');
    expect(cnpj.valid).toBeTrue();

    const price = fb.nonNullable.control(0, [minNumberValidator(0.01, 'Preço deve ser maior que zero.')]);
    expect(readControlError(price, true)).toBe('Preço deve ser maior que zero.');

    const secondaryAddr = createAddressFormGroup(fb, { cidade: 'Brasília' }, false);
    secondaryAddr.updateValueAndValidity();
    expect(secondaryAddr.controls.cep.errors?.['requiredForAddress']).toBeDefined();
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
