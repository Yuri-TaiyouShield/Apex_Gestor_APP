import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from './api-config.service';
import { ApiReadinessService } from './api-readiness.service';
import { LICENSE_STATUS_KEY, LicenseContextService } from './license-context.service';
import { LicenseService } from './license.service';
import { LicenseValidationResponse, TenantEntitlementResponse } from './models';
import { TenantFeatureService } from './tenant-feature.service';

describe('LicenseService', () => {
  let service: LicenseService;
  let httpMock: HttpTestingController;
  let contextSpy: jasmine.SpyObj<LicenseContextService>;
  let featuresSpy: jasmine.SpyObj<TenantFeatureService>;

  beforeEach(() => {
    localStorage.clear();

    contextSpy = jasmine.createSpyObj<LicenseContextService>(
      'LicenseContextService',
      ['tenantCode', 'storeTenantCode', 'storeLicenseKey', 'readLicenseKey', 'deviceInfo']
    );
    contextSpy.tenantCode.and.returnValue('tenant-a');
    contextSpy.storeLicenseKey.and.resolveTo();
    contextSpy.readLicenseKey.and.resolveTo('LIC-STORED-1');
    contextSpy.deviceInfo.and.resolveTo({
      deviceFingerprint: 'fp-test-1',
      deviceLabel: 'Chrome Test',
      platform: 'WEB',
      appId: 'desktop'
    });

    featuresSpy = jasmine.createSpyObj<TenantFeatureService>(
      'TenantFeatureService',
      ['updateFromLicense', 'updateFromEntitlement']
    );

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        LicenseService,
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://localhost:8080${p}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(void 0) } },
        { provide: LicenseContextService, useValue: contextSpy },
        { provide: TenantFeatureService, useValue: featuresSpy }
      ]
    });

    service = TestBed.inject(LicenseService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('valida licenca ativa, persiste chave, tenantCode e cache local', (done) => {
    const mockResponse: LicenseValidationResponse = {
      valid: true,
      status: 'ATIVO',
      message: 'Licença válida',
      tenantCode: 'tenant-resp',
      tenantName: 'Loja Teste',
      subscriptionTier: 'PREMIUM',
      features: ['BASIC_PRICING', 'ADVANCED_FINANCE']
    };

    service.validate('LIC-VALID-1').subscribe((res) => {
      expect(res.valid).toBeTrue();
      expect(contextSpy.storeTenantCode).toHaveBeenCalledWith('tenant-resp');
      expect(featuresSpy.updateFromLicense).toHaveBeenCalledWith(mockResponse);
      expect(contextSpy.storeLicenseKey).toHaveBeenCalledWith('LIC-VALID-1');
      expect(service.readCachedStatus()?.tenantCode).toBe('tenant-resp');
      done();
    });

    setTimeout(() => {
      const req = httpMock.expectOne('http://localhost:8080/api/licenses/validate');
      expect(req.request.method).toBe('POST');
      expect(req.request.body.licenseKey).toBe('LIC-VALID-1');
      expect(req.request.body.tenantCode).toBe('tenant-a');
      req.flush(mockResponse);
    });
  });

  it('nao persiste licenseKey quando resposta e invalida e faz fallback de tenantCode', (done) => {
    const invalidResponse: LicenseValidationResponse = {
      valid: false,
      status: 'BLOQUEADO',
      message: 'Licença expirada'
    };

    service.validate('LIC-BAD').subscribe((res) => {
      expect(res.valid).toBeFalse();
      expect(contextSpy.storeTenantCode).toHaveBeenCalledWith('tenant-a');
      expect(contextSpy.storeLicenseKey).not.toHaveBeenCalled();
      expect(featuresSpy.updateFromLicense).toHaveBeenCalledWith(invalidResponse);
      done();
    });

    setTimeout(() => {
      const req = httpMock.expectOne('http://localhost:8080/api/licenses/validate');
      req.flush(invalidResponse);
    });
  });

  it('sincroniza entitlement sem cache previo e com cache existente', () => {
    const ent1: TenantEntitlementResponse = {
      empresaId: 1,
      tenantCode: 'tenant-ent',
      tenantName: 'Tenant Ent',
      status: 'ATIVO',
      subscriptionTier: 'PRO',
      features: ['FINANCIAL_CORE'],
      contingenciaAte: '2026-12-31T00:00:00Z',
      gracePeriodHoras: 24,
      emGracePeriod: false
    };

    let result1: TenantEntitlementResponse | undefined;
    service.loadEntitlement().subscribe((r) => {
      result1 = r;
    });

    const req1 = httpMock.expectOne('http://localhost:8080/api/licenses/entitlement');
    expect(req1.request.method).toBe('GET');
    req1.flush(ent1);

    expect(result1?.tenantCode).toBe('tenant-ent');
    expect(contextSpy.storeTenantCode).toHaveBeenCalledWith('tenant-ent');
    expect(featuresSpy.updateFromEntitlement).toHaveBeenCalledWith(ent1);
    const cached1 = service.readCachedStatus();
    expect(cached1?.valid).toBeTrue();
    expect(cached1?.message).toBe('Entitlement sincronizado.');
    expect(cached1?.degradedMode).toBeFalse();

    // Segunda sincronizacao com cache previo preservando valid=false e sem tenantCode na resposta
    localStorage.setItem(LICENSE_STATUS_KEY, JSON.stringify({
      valid: false,
      status: 'GRACE_PERIOD',
      message: 'Em carência'
    }));
    const ent2: TenantEntitlementResponse = {
      empresaId: 1,
      tenantCode: undefined as unknown as string,
      tenantName: 'Tenant Grace',
      status: 'GRACE_PERIOD',
      subscriptionTier: 'ESSENTIAL',
      features: ['BASIC_PRICING'],
      gracePeriodHoras: 24,
      emGracePeriod: true
    };
    service.loadEntitlement().subscribe();
    const req2 = httpMock.expectOne('http://localhost:8080/api/licenses/entitlement');
    req2.flush(ent2);

    expect(contextSpy.storeTenantCode).toHaveBeenCalledWith('tenant-a');
    const cached2 = service.readCachedStatus();
    expect(cached2?.valid).toBeFalse();
    expect(cached2?.message).toBe('Em carência');
    expect(cached2?.degradedMode).toBeTrue();
  });

  it('le chave armazenada, deviceInfo e trata cache ausente ou corrompido', async () => {
    expect(service.readCachedStatus()).toBeNull();
    localStorage.setItem(LICENSE_STATUS_KEY, '{invalid-json');
    expect(service.readCachedStatus()).toBeNull();

    expect(await service.readLicenseKey()).toBe('LIC-STORED-1');
    const dev = await service.deviceInfo();
    expect(dev.deviceFingerprint).toBe('fp-test-1');
  });
});
