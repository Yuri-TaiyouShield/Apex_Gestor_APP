export interface LoginRequest {
  login: string;
  senha: string;
  totpCode?: string;
  consentVersion?: string;
  acceptedPrivacyTerms?: boolean;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresAt: string;
  tokenType: 'Bearer';
  usuarioId: number;
  nome: string;
  login: string;
  roles: string[];
  empresaId?: number;
  filialId?: number;
  filialNome?: string;
  filialCnpj?: string;
  matriz?: boolean;
}

export interface B2cCartMergeItem {
  produtoId: number;
  quantidade: number;
}

export interface B2cCartMergeRequest {
  clienteId: number;
  itens: B2cCartMergeItem[];
}

export interface B2cCartMergeResponse {
  cartId: number;
  clienteId: number;
  totalItems: number;
  subtotal: number;
  status: string;
}

export interface ConsentRequest {
  titularId?: string;
  tipoTitular: string;
  documento?: string;
  versao: string;
  canal: string;
}

export interface PrivacyRequestPayload {
  titularId: string;
  tipoTitular?: string;
  tipo: 'EXPORTACAO' | 'EXCLUSAO' | 'ANONIMIZACAO';
  justificativa: string;
}

export interface LgpdSimulacaoAnonimizacao {
  clienteId: number;
  elegivelAnonimizacaoPessoal: boolean;
  bloqueioOperacionalAtivo: boolean;
  bloqueioExclusaoFisicaPorRetencaoLegal: boolean;
  vendasVinculadas: number;
  contasReceberEmAberto: number;
  creditosAtivos: number;
  obrigacoesRetencao: string[];
  camposAnonimizados: string[];
  camposPreservadosPorObrigacaoLegal: string[];
  exigeAprovacaoSegundoResponsavel: boolean;
  responsaveisElegiveisEmpresa: number;
  simulacaoHash: string;
}

export interface LgpdConfirmacaoAnonimizacaoRequest {
  confirmadoExplicito: boolean;
  justificativa: string;
  simulacaoHash: string;
  solicitacaoId?: number;
}

export interface LicenseValidationRequest {
  licenseKey: string;
  deviceFingerprint: string;
  deviceLabel: string;
  platform: string;
  appVersion: string;
  appId: string;
  tenantCode?: string;
}

export interface TenantBranding {
  primaryColor: string;
  secondaryColor: string;
  logoUrl?: string;
  storefrontName: string;
}

export interface LicenseValidationResponse {
  valid: boolean;
  status: string;
  message: string;
  expiresAt?: string;
  remainingActivations?: number;
  deviceHash?: string;
  appId?: string;
  licensePlan?: string;
  allowedApps?: string[];
  activatedApps?: string[];
  tenantCode?: string;
  tenantName?: string;
  subscriptionTier?: string;
  features?: string[];
  branding?: TenantBranding | null;
  contingenciaAte?: string;
  degradedMode?: boolean;
}

export interface TenantEntitlementResponse {
  empresaId: number;
  tenantCode: string;
  tenantName: string;
  subscriptionTier: string;
  features: string[];
  status: string;
  validoAte?: string;
  ultimaValidacaoEm?: string;
  contingenciaAte?: string;
  gracePeriodHoras: number;
  emGracePeriod: boolean;
}
