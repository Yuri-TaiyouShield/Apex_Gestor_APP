import { FormArray, FormBuilder, FormControl, Validators } from '@angular/forms';

import {
  applyServerFieldErrors,
  cepValidator,
  clearServerFieldErrors,
  cnpjValidator,
  cpfCnpjValidator,
  createAddressFormGroup,
  formatDocumentDisplay,
  isMaskedPiiValue,
  isValidCep,
  isValidCnpj,
  isValidCpf,
  isValidPhoneBr,
  minNumberValidator,
  nonBlankValidator,
  optionalEmailValidator,
  phoneBrValidator,
  readControlError,
  secondaryAddressGroupValidator,
  strongPasswordValidator
} from './form-validators';

describe('form-validators', () => {
  const fb = new FormBuilder();

  it('valida senha forte conforme Politica UsuarioService e torna opcional na edicao', () => {
    let requirePwd = true;
    const ctrl = fb.nonNullable.control('', [strongPasswordValidator(() => requirePwd)]);

    expect(ctrl.valid).toBeFalse();
    expect(ctrl.errors?.['required']).toBeTrue();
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
    cnpj.setValue('');
    expect(cnpj.valid).toBeTrue();
    cnpj.setValue('11.***.***/0001-81');
    expect(cnpj.valid).toBeTrue();

    const price = fb.nonNullable.control(0, [minNumberValidator(0.01, 'Preço deve ser maior que zero.')]);
    expect(readControlError(price, true)).toBe('Preço deve ser maior que zero.');
    const priceDefaultMsg = fb.nonNullable.control(-1, [minNumberValidator(10)]);
    expect(readControlError(priceDefaultMsg, true)).toContain('10');
    const priceEmpty = fb.control<string | null>(null, [minNumberValidator(1)]);
    expect(priceEmpty.valid).toBeTrue();
    const priceValid = fb.nonNullable.control(15, [minNumberValidator(10)]);
    expect(priceValid.valid).toBeTrue();

    const secondaryAddr = createAddressFormGroup(fb, { cidade: 'Brasília' }, false);
    secondaryAddr.updateValueAndValidity();
    expect(secondaryAddr.controls.cep.errors?.['requiredForAddress']).toBeDefined();

    // Limpa requiredForAddress quando o endereco secundario fica vazio, preservando outros erros se houver
    secondaryAddr.controls.cidade.setValue('');
    secondaryAddr.controls.cep.setErrors({ requiredForAddress: 'Informe', customErr: true });
    secondaryAddr.updateValueAndValidity();
    expect(secondaryAddr.controls.cep.errors?.['requiredForAddress']).toBeUndefined();
    expect(secondaryAddr.controls.cep.errors?.['customErr']).toBeTrue();

    // Sem erros previos, fica null
    secondaryAddr.controls.cep.setErrors({ requiredForAddress: 'Informe' });
    secondaryAddr.updateValueAndValidity();
    expect(secondaryAddr.controls.cep.errors).toBeNull();

    // Non-FormGroup e CEP preenchido no secondaryAddressGroupValidator
    const plainCtrl = new FormControl('');
    expect(secondaryAddressGroupValidator()(plainCtrl)).toBeNull();
    const filledSecondary = createAddressFormGroup(fb, { cep: '70070-100', cidade: 'Brasília' }, false);
    expect(filledSecondary.valid).toBeTrue();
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

    const cpfCtrl = fb.nonNullable.control('123', [cpfCnpjValidator(() => 1)]);
    expect(cpfCtrl.errors?.['invalidDocument']).toContain('11 dígitos');
    cpfCtrl.setValue('000.000.000-00');
    expect(cpfCtrl.errors?.['invalidDocument']).toContain('CPF inválido');
    cpfCtrl.setValue('529.982.247-25');
    expect(cpfCtrl.valid).toBeTrue();
  });

  it('valida CEP, telefone brasileiro, e-mail opcional, nonBlank e formatDocumentDisplay', () => {
    expect(isMaskedPiiValue(123)).toBeFalse();
    expect(isMaskedPiiValue('(**) ****-1234')).toBeTrue();
    expect(formatDocumentDisplay(undefined)).toBe('-');
    expect(formatDocumentDisplay('***.***.***-09')).toBe('***.***.***-09');
    expect(formatDocumentDisplay('12345678909')).toBe('123.456.789-09');
    expect(formatDocumentDisplay('11222333000181')).toBe('11.222.333/0001-81');
    expect(formatDocumentDisplay('DOC-CURTO')).toBe('DOC-CURTO');

    const nb = fb.nonNullable.control('   ', [nonBlankValidator()]);
    expect(nb.errors?.['required']).toBeTrue();
    nb.setValue('ok');
    expect(nb.valid).toBeTrue();

    expect(isValidCep('70070-100')).toBeTrue();
    expect(isValidCep('70070100')).toBeTrue();
    expect(isValidCep('7007')).toBeFalse();

    const cepOpt = fb.nonNullable.control('', [cepValidator(false)]);
    expect(cepOpt.valid).toBeTrue();
    cepOpt.setValue('***-100');
    expect(cepOpt.valid).toBeTrue();
    cepOpt.setValue('70.070-100');
    expect(cepOpt.valid).toBeTrue();

    const cepReq = fb.nonNullable.control('', [cepValidator(true)]);
    expect(cepReq.errors?.['required']).toBeTrue();
    cepReq.setValue('1234');
    expect(cepReq.errors?.['invalidCep']).toBeDefined();

    expect(isValidPhoneBr('(61) 99999-8888')).toBeTrue();
    expect(isValidPhoneBr('(61) 3333-4444')).toBeTrue();
    expect(isValidPhoneBr('(61) 88888-8888')).toBeFalse();
    expect(isValidPhoneBr('(09) 99999-8888')).toBeFalse();
    expect(isValidPhoneBr('11111111111')).toBeFalse();
    expect(isValidPhoneBr('12345')).toBeFalse();

    const phoneOpt = fb.nonNullable.control('', [phoneBrValidator()]);
    expect(phoneOpt.valid).toBeTrue();
    phoneOpt.setValue('(61) ****-8888');
    expect(phoneOpt.valid).toBeTrue();

    const phoneReq = fb.nonNullable.control('', [phoneBrValidator(true)]);
    expect(phoneReq.errors?.['required']).toBeTrue();
    phoneReq.setValue('123');
    expect(readControlError(phoneReq, true)).toContain('DDD');
    phoneReq.setValue('(11) 98765-4321');
    expect(phoneReq.valid).toBeTrue();

    const emailCtrl = fb.nonNullable.control('', [optionalEmailValidator()]);
    expect(emailCtrl.valid).toBeTrue();
    emailCtrl.setValue('***@***.com');
    expect(emailCtrl.valid).toBeTrue();
    emailCtrl.setValue('invalido');
    expect(emailCtrl.errors?.['invalidEmail']).toBeDefined();
    emailCtrl.setValue('contato@apex.com.br');
    expect(emailCtrl.valid).toBeTrue();
  });

  it('aplica/limpa erros do servidor (incluindo aliases e FormArray) e le erros de controle', () => {
    const form = fb.group({
      nome: ['', Validators.required],
      custom: ['x'],
      enderecos: new FormArray([
        fb.group({ cep: [''] })
      ])
    });

    // Controle nao tocado e nao submetido retorna null
    expect(readControlError(form.controls.nome, false)).toBeNull();
    expect(readControlError(form.controls.nome, true)).toBe('Campo obrigatório.');

    form.controls.custom.setErrors({ customProblem: true });
    expect(readControlError(form.controls.custom, true)).toBe('Valor inválido.');
    form.controls.custom.setErrors(null);
    expect(readControlError(form.controls.custom, true)).toBeNull();

    applyServerFieldErrors(
      form,
      {
        nomeUsuario: 'Login indisponível',
        'enderecos.0.cep': 'CEP inválido no servidor',
        campoInexistente: 'Ignorado'
      },
      { nomeUsuario: 'nome' }
    );
    expect(readControlError(form.controls.nome, true)).toBe('Login indisponível');
    expect(form.controls.enderecos.at(0).get('cep')?.errors?.['server']).toBe('CEP inválido no servidor');

    clearServerFieldErrors(form);
    expect(form.controls.nome.errors?.['server']).toBeUndefined();
    expect(form.controls.nome.errors?.['required']).toBeTrue();
    expect(form.controls.enderecos.at(0).get('cep')?.errors).toBeNull();
  });
});
