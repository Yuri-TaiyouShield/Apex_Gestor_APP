import {
  AbstractControl,
  FormArray,
  FormBuilder,
  FormControl,
  FormGroup,
  ValidationErrors,
  ValidatorFn
} from '@angular/forms';

import { Endereco } from './models';

export type AddressFormGroup = FormGroup<{
  idEndereco: FormControl<number | null>;
  cep: FormControl<string>;
  uf: FormControl<string>;
  estado: FormControl<string>;
  cidade: FormControl<string>;
  bairro: FormControl<string>;
  logradouro: FormControl<string>;
  numero: FormControl<string>;
  complemento: FormControl<string>;
}>;

export function isMaskedPiiValue(value: unknown): boolean {
  if (typeof value !== 'string') {
    return false;
  }
  const trimmed = value.trim();
  return trimmed.includes('***') || trimmed.includes('(**)');
}

export function onlyDigits(value: string): string {
  return value.replace(/\D/g, '');
}

export function formatDocumentDisplay(value?: string): string {
  if (!value) {
    return '-';
  }
  if (isMaskedPiiValue(value)) {
    return value;
  }
  const digits = onlyDigits(value);
  if (digits.length === 11) {
    return digits.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4');
  }
  if (digits.length === 14) {
    return digits.replace(/(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})/, '$1.$2.$3/$4-$5');
  }
  return value;
}

export function nonBlankValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const val = String(control.value ?? '').trim();
    return val.length > 0 ? null : { required: true };
  };
}

export function isValidCpf(value: string): boolean {
  const digits = onlyDigits(value);
  if (digits.length !== 11 || /^(\d)\1{10}$/.test(digits)) {
    return false;
  }
  const calcDigit = (length: number): number => {
    let sum = 0;
    for (let i = 0; i < length; i++) {
      sum += Number(digits[i]) * (length + 1 - i);
    }
    const remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  };
  return calcDigit(9) === Number(digits[9]) && calcDigit(10) === Number(digits[10]);
}

export function isValidCnpj(value: string): boolean {
  const digits = onlyDigits(value);
  if (digits.length !== 14 || /^(\d)\1{13}$/.test(digits)) {
    return false;
  }
  const calcDigit = (weights: readonly number[]): number => {
    let sum = 0;
    for (let i = 0; i < weights.length; i++) {
      sum += Number(digits[i]) * weights[i];
    }
    const remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  };
  const d1 = calcDigit([5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]);
  const d2 = calcDigit([6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]);
  return d1 === Number(digits[12]) && d2 === Number(digits[13]);
}

export function isValidCep(value: string): boolean {
  const trimmed = value.trim();
  return /^\d{5}-?\d{3}$/.test(trimmed) || onlyDigits(trimmed).length === 8;
}

export function isValidPhoneBr(value: string): boolean {
  const digits = onlyDigits(value);
  if (digits.length !== 10 && digits.length !== 11) {
    return false;
  }
  if (/^(\d)\1+$/.test(digits)) {
    return false;
  }
  const ddd = Number(digits.slice(0, 2));
  if (ddd < 11 || ddd > 99) {
    return false;
  }
  if (digits.length === 11 && digits[2] !== '9') {
    return false;
  }
  return true;
}

export function cpfCnpjValidator(getDocType: () => number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw || isMaskedPiiValue(raw)) {
      return null;
    }
    const digits = onlyDigits(raw);
    const docType = getDocType();
    if (docType === 2) {
      if (digits.length !== 14) {
        return { invalidDocument: 'Informe um CNPJ válido com 14 dígitos.' };
      }
      return isValidCnpj(digits) ? null : { invalidDocument: 'CNPJ inválido. Verifique os dígitos informados.' };
    }
    if (digits.length !== 11) {
      return { invalidDocument: 'Informe um CPF válido com 11 dígitos.' };
    }
    return isValidCpf(digits) ? null : { invalidDocument: 'CPF inválido. Verifique os dígitos informados.' };
  };
}

export function cnpjValidator(): ValidatorFn {
  return cpfCnpjValidator(() => 2);
}

export function cepValidator(required: boolean): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw) {
      return required ? { required: true } : null;
    }
    if (isMaskedPiiValue(raw)) {
      return null;
    }
    return /^\d{5}-?\d{3}$/.test(raw) || /^\d{2}\.\d{3}-?\d{3}$/.test(raw)
      ? null
      : { invalidCep: 'Informe um CEP válido no formato 00000-000.' };
  };
}

export function phoneBrValidator(required = false): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw) {
      return required ? { required: true } : null;
    }
    if (isMaskedPiiValue(raw)) {
      return null;
    }
    return isValidPhoneBr(raw)
      ? null
      : { invalidPhone: 'Informe um telefone ou celular válido com DDD.' };
  };
}

export function secondaryAddressGroupValidator(): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    if (!(group instanceof FormGroup)) {
      return null;
    }
    const cepCtrl = group.get('cep');
    const cepVal = String(cepCtrl?.value ?? '').trim();
    if (cepVal) {
      return null;
    }
    const otherKeys = ['uf', 'estado', 'cidade', 'bairro', 'logradouro', 'numero', 'complemento'];
    const hasOtherContent = otherKeys.some((key) => String(group.get(key)?.value ?? '').trim().length > 0);
    if (!hasOtherContent) {
      if (cepCtrl?.errors?.['requiredForAddress']) {
        const next = { ...cepCtrl.errors };
        delete next['requiredForAddress'];
        cepCtrl.setErrors(Object.keys(next).length > 0 ? next : null);
      }
      return null;
    }
    cepCtrl?.setErrors({ ...(cepCtrl.errors ?? {}), requiredForAddress: 'Informe o CEP deste endereço.' });
    return { addressRequiresCep: true };
  };
}

export function optionalEmailValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw || isMaskedPiiValue(raw)) {
      return null;
    }
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(raw)
      ? null
      : { invalidEmail: 'Informe um e-mail válido.' };
  };
}

export function minNumberValidator(min: number, message?: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = control.value;
    if (raw === null || raw === undefined || String(raw).trim() === '') {
      return null;
    }
    const parsed = Number(raw);
    if (!Number.isFinite(parsed) || parsed < min) {
      return { minNumber: message ?? `Valor mínimo permitido é ${min}.` };
    }
    return null;
  };
}

export function strongPasswordValidator(required: () => boolean): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '');
    if (!raw.trim()) {
      return required() ? { required: true } : null;
    }
    const valid = raw.length >= 8
      && /[A-Z]/.test(raw)
      && /[a-z]/.test(raw)
      && /\d/.test(raw)
      && /[^A-Za-z0-9]/.test(raw);
    return valid
      ? null
      : { weakPassword: 'A senha deve ter ao menos 8 caracteres, maiúscula, minúscula, número e símbolo.' };
  };
}

export function createAddressFormGroup(
  fb: FormBuilder,
  addr: Partial<Endereco> = {},
  isPrimary = true
): AddressFormGroup {
  return fb.group(
    {
      idEndereco: fb.control<number | null>(addr.idEndereco ?? null),
      cep: fb.nonNullable.control(addr.cep ?? '', [cepValidator(isPrimary)]),
      uf: fb.nonNullable.control(addr.uf ?? ''),
      estado: fb.nonNullable.control(addr.estado ?? ''),
      cidade: fb.nonNullable.control(addr.cidade ?? ''),
      bairro: fb.nonNullable.control(addr.bairro ?? ''),
      logradouro: fb.nonNullable.control(addr.logradouro ?? ''),
      numero: fb.nonNullable.control(addr.numero ?? ''),
      complemento: fb.nonNullable.control(addr.complemento ?? '')
    },
    isPrimary ? undefined : { validators: secondaryAddressGroupValidator() }
  );
}

export function applyServerFieldErrors(
  form: FormGroup,
  fieldErrors: Record<string, string>,
  aliases: Record<string, string> = {}
): void {
  for (const [rawPath, msg] of Object.entries(fieldErrors)) {
    const resolvedPath = aliases[rawPath] ?? rawPath;
    const control = form.get(resolvedPath);
    if (control) {
      control.setErrors({ ...(control.errors ?? {}), server: msg });
      control.markAsTouched();
    }
  }
}

export function clearServerFieldErrors(control: AbstractControl): void {
  if (control.errors && 'server' in control.errors) {
    const rest = { ...control.errors };
    delete rest['server'];
    control.setErrors(Object.keys(rest).length > 0 ? rest : null);
  }
  if (control instanceof FormGroup || control instanceof FormArray) {
    Object.values(control.controls).forEach(clearServerFieldErrors);
  }
}

export function readControlError(control: AbstractControl, submittedAttempt: boolean): string | null {
  if (!(control.invalid && (control.touched || submittedAttempt))) {
    return null;
  }
  const errors = control.errors;
  if (!errors) {
    return null;
  }
  for (const key of ['server', 'requiredForAddress', 'invalidDocument', 'invalidCep', 'invalidPhone', 'invalidEmail', 'minNumber', 'weakPassword']) {
    if (typeof errors[key] === 'string') {
      return errors[key];
    }
  }
  if (errors['required']) {
    return 'Campo obrigatório.';
  }
  return 'Valor inválido.';
}
