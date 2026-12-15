import { Injectable, computed, signal } from '@angular/core';

import { DEFAULT_PERSONA } from './app-variant';
import { ApexRole, Persona } from './models';

const STORAGE_KEY = 'apex.persona';
const ROLES_STORAGE_KEY = 'apex.roles';
const EMPRESA_STORAGE_KEY = 'apex.activeEmpresaId';
const FILIAL_STORAGE_KEY = 'apex.activeFilialId';
const FILIAL_NOME_KEY = 'apex.activeFilialNome';
const FILIAL_CNPJ_KEY = 'apex.activeFilialCnpj';

@Injectable({ providedIn: 'root' })
export class SessionService {
  readonly persona = signal<Persona>(this.readPersona());
  readonly roles = signal<ApexRole[]>(this.readRoles());
  readonly activeEmpresaId = signal<number | null>(this.readPositiveInt(EMPRESA_STORAGE_KEY));
  readonly activeFilialId = signal<number | null>(this.readPositiveInt(FILIAL_STORAGE_KEY));
  readonly activeFilialNome = signal<string | null>(this.readOptionalString(FILIAL_NOME_KEY));
  readonly activeFilialCnpj = signal<string | null>(this.readOptionalString(FILIAL_CNPJ_KEY));
  readonly accessIssue = signal<string | null>(null);
  readonly roleLabel = computed(() => {
    const primaryRole = this.roles()[0];
    const roleLabels: Partial<Record<ApexRole, string>> = {
      ROLE_SYSADMIN: 'Sysadmin',
      ROLE_DONO_GERENTE: 'Dono/Gerente',
      ROLE_DONO: 'Dono',
      ROLE_FINANCEIRO: 'Financeiro',
      ROLE_VENDEDOR: 'Vendedor',
      ROLE_CAIXA: 'Caixa',
      ROLE_GERENTE: 'Gerente',
      ROLE_GESTOR: 'Gestor',
      ROLE_SUPERVISOR: 'Supervisor',
      ROLE_ADMIN: 'Administrador',
      ROLE_ADMINISTRACAO: 'Administração',
      ROLE_FINANCAS: 'Finanças',
      ROLE_ADMIN_MASTER: 'Admin Master',
      ROLE_ADVOGADO: 'Advogado',
      ROLE_CONTADOR: 'Contador',
      ROLE_AUDITOR: 'Auditor',
      ROLE_DESPACHANTE: 'Despachante',
      ROLE_ESTOQUISTA: 'Estoquista',
      ROLE_MOTORISTA: 'Motorista',
      ROLE_SEPARADOR: 'Separador',
      ROLE_CONFERENTE: 'Conferente',
      ROLE_CLIENTE_B2C: 'Cliente'
    };
    if (primaryRole && roleLabels[primaryRole]) {
      return roleLabels[primaryRole];
    }
    const labels: Record<Persona, string> = {
      cliente: 'Cliente',
      vendedor: 'Vendedor',
      gerente: 'Gerente',
      admin: 'Administrador'
    };
    return labels[this.persona()];
  });

  setPersona(persona: Persona): void {
    localStorage.setItem(STORAGE_KEY, persona);
    this.persona.set(persona);
  }

  setRoles(roles: string[]): void {
    const normalized = roles.map((role) => this.normalizeRole(role));
    localStorage.setItem(ROLES_STORAGE_KEY, JSON.stringify(normalized));
    this.roles.set(normalized);
  }

  setTenantBranchContext(ctx: {
    empresaId?: number | null;
    filialId?: number | null;
    filialNome?: string | null;
    filialCnpj?: string | null;
  }): void {
    this.writeStorageNumber(EMPRESA_STORAGE_KEY, ctx.empresaId);
    this.writeStorageNumber(FILIAL_STORAGE_KEY, ctx.filialId);
    this.writeStorageString(FILIAL_NOME_KEY, ctx.filialNome);
    this.writeStorageString(FILIAL_CNPJ_KEY, ctx.filialCnpj);
    this.activeEmpresaId.set(ctx.empresaId ?? null);
    this.activeFilialId.set(ctx.filialId ?? null);
    this.activeFilialNome.set(ctx.filialNome ?? null);
    this.activeFilialCnpj.set(ctx.filialCnpj ?? null);
  }

  clearAuthContext(): void {
    localStorage.removeItem(ROLES_STORAGE_KEY);
    localStorage.removeItem(STORAGE_KEY);
    localStorage.removeItem(EMPRESA_STORAGE_KEY);
    localStorage.removeItem(FILIAL_STORAGE_KEY);
    localStorage.removeItem(FILIAL_NOME_KEY);
    localStorage.removeItem(FILIAL_CNPJ_KEY);
    this.roles.set([]);
    this.persona.set(DEFAULT_PERSONA);
    this.activeEmpresaId.set(null);
    this.activeFilialId.set(null);
    this.activeFilialNome.set(null);
    this.activeFilialCnpj.set(null);
    this.accessIssue.set(null);
  }

  setAccessIssue(message: string | null): void {
    this.accessIssue.set(message);
  }

  hasAnyRole(roles: readonly ApexRole[] | undefined): boolean {
    if (!roles || roles.length === 0) {
      return true;
    }
    const current = new Set(this.roles());
    return roles.some((role) => current.has(role));
  }

  normalizeRole(role: string): ApexRole {
    const normalized = role.startsWith('ROLE_') ? role : `ROLE_${role}`;
    return normalized as ApexRole;
  }

  private readPersona(): Persona {
    const value = localStorage.getItem(STORAGE_KEY);
    if (value === 'cliente' || value === 'vendedor' || value === 'gerente' || value === 'admin') {
      return value;
    }
    return DEFAULT_PERSONA;
  }

  private readRoles(): ApexRole[] {
    const value = localStorage.getItem(ROLES_STORAGE_KEY);
    if (!value) {
      return [];
    }
    try {
      const roles = JSON.parse(value) as string[];
      return roles.map((role) => this.normalizeRole(role));
    } catch {
      return [];
    }
  }

  private readPositiveInt(key: string): number | null {
    const raw = localStorage.getItem(key);
    const parsed = raw ? Number(raw) : NaN;
    return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
  }

  private readOptionalString(key: string): string | null {
    const raw = localStorage.getItem(key);
    return raw && raw.trim() ? raw : null;
  }

  private writeStorageNumber(key: string, value?: number | null): void {
    if (value !== undefined && value !== null && Number.isFinite(value) && value > 0) {
      localStorage.setItem(key, String(value));
    } else {
      localStorage.removeItem(key);
    }
  }

  private writeStorageString(key: string, value?: string | null): void {
    if (value && value.trim()) {
      localStorage.setItem(key, value.trim());
    } else {
      localStorage.removeItem(key);
    }
  }
}
