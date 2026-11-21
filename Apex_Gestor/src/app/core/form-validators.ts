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

export function cpfCnpjValidator(getDocType: () => number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw || isMaskedPiiValue(raw)) {
      return null;
    }
    const digits = onlyDigits(raw);
    const docType = getDocType();
    if (docType === 2) {
      return digits.length === 14 ? null : { invalidDocument: 'Informe um CNPJ válido com 14 dígitos.' };
    }
    return digits.length === 11 ? null : { invalidDocument: 'Informe um CPF válido com 11 dígitos.' };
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
    const digits = onlyDigits(raw);
    return digits.length === 8 ? null : { invalidCep: 'Informe um CEP com 8 dígitos.' };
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
  for (const key of ['server', 'requiredForAddress', 'invalidDocument', 'invalidCep', 'invalidEmail', 'minNumber', 'weakPassword']) {
    if (typeof errors[key] === 'string') {
      return errors[key];
    }
  }
  if (errors['required']) {
    return 'Campo obrigatório.';
  }
  return 'Valor inválido.';
}
