export type Persona = 'cliente' | 'vendedor' | 'gerente' | 'admin';

export type ApexRole =
  | 'ROLE_SYSADMIN'
  | 'ROLE_DONO_GERENTE'
  | 'ROLE_DONO'
  | 'ROLE_FINANCEIRO'
  | 'ROLE_VENDEDOR'
  | 'ROLE_CAIXA'
  | 'ROLE_DESPACHANTE'
  | 'ROLE_CLIENTE_B2C'
  | 'ROLE_ADMIN'
  | 'ROLE_ADMIN_MASTER'
  | 'ROLE_GERENTE'
  | 'ROLE_GESTOR'
  | 'ROLE_FINANCAS'
  | 'ROLE_ADMINISTRACAO'
  | 'ROLE_AUDITOR'
  | 'ROLE_CONTADOR'
  | 'ROLE_ADVOGADO'
  | 'ROLE_SUPERVISOR'
  | 'ROLE_ESTOQUISTA'
  | 'ROLE_MOTORISTA'
  | 'ROLE_SEPARADOR'
  | 'ROLE_CONFERENTE';

export interface Identifiable {
  [key: string]: unknown;
}

export interface Endereco {
  idEndereco?: number;
  estado?: string;
  cidade?: string;
  cep: string;
  bairro?: string;
  logradouro?: string;
  uf?: string;
  numero?: string;
  complemento?: string;
  referencia?: string;
  instrucoesAcesso?: string;
  regiaoEntregaId?: number | null;
  padraoEntrega?: boolean;
  latitude?: number | null;
  longitude?: number | null;
}

export interface Usuario {
  idUsuario?: number;
  nome: string;
  login: string;
  senha?: string;
  dataNascimento?: string;
  status?: number;
  perfil?: {
    idPerfil?: number;
    nome?: string;
    status?: number;
  };
}

export interface Menu {
  idMenu?: number;
  nome: string;
  link: string;
  icone?: string;
  exibir?: number;
  perfis?: Perfil[];
}

export interface Perfil {
  idPerfil?: number;
  nome: string;
  status?: number;
  menus?: Menu[];
}

export interface FilialInfo {
  idFilial: number;
  empresaId: number;
  nome: string;
  codigo?: string;
  cnpj?: string;
  razaoSocial?: string;
  nomeFantasia?: string;
  inscricaoEstadual?: string;
  matriz?: boolean;
  status: number;
  criadoEm?: string;
}

export interface EntityField {
  key: string;
  label: string;
  type: 'text' | 'number' | 'date';
  required?: boolean;
  placeholder?: string;
  group?: string;
}

export interface EntityConfig {
  key: string;
  title: string;
  singularTitle?: string;
  subtitle: string;
  endpoint: string;
  idKey: string;
  searchKeys: string[];
  searchPlaceholder?: string;
  columns: Array<{
    key: string;
    label: string;
    format?: 'currency' | 'status' | 'date' | 'nested';
  }>;
  fields: EntityField[];
  deactivatePath?: (id: number | string) => string;
  reactivatePath?: (id: number | string) => string;
}

export interface FilialRequest {
  nome: string;
  codigo?: string;
  cnpj?: string;
  razaoSocial?: string;
  nomeFantasia?: string;
  inscricaoEstadual?: string;
  matriz?: boolean;
  status?: number;
}
