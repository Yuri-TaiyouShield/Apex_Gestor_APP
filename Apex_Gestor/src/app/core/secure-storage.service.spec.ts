import { TestBed } from '@angular/core/testing';
import { Capacitor, CapacitorException, ExceptionCode } from '@capacitor/core';

import {
  APEX_SECURE_STORAGE_PLUGIN,
  ApexSecureStoragePlugin,
  SecureStorageService
} from './secure-storage.service';

describe('SecureStorageService', () => {
  let service: SecureStorageService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
    service = TestBed.inject(SecureStorageService);
  });

  afterEach(() => {
    delete window.apexDesktop;
    localStorage.clear();
  });

  it('mantém segredos apenas em memória no ambiente Web e limpa legado do localStorage', async () => {
    localStorage.setItem('apex.refreshToken', 'refresh-legado-inseguro');

    await service.setItem('apex.refreshToken', 'refresh-em-memoria');

    expect(localStorage.getItem('apex.refreshToken')).toBeNull();
    await expectAsync(service.getItem('apex.refreshToken')).toBeResolvedTo('refresh-em-memoria');

    await service.removeItem('apex.refreshToken');
    await expectAsync(service.getItem('apex.refreshToken')).toBeResolvedTo(null);
  });

  it('delega ao armazenamento seguro desktop (Electron safeStorage) quando disponível', async () => {
    const secureStorage = {
      getItem: jasmine.createSpy('getItem').and.resolveTo('sealed-refresh'),
      setItem: jasmine.createSpy('setItem').and.resolveTo(true),
      removeItem: jasmine.createSpy('removeItem').and.resolveTo(true)
    };
    window.apexDesktop = { isDesktop: true, secureStorage };

    await service.setItem('apex.refreshToken', 'refresh-novo');
    const stored = await service.getItem('apex.refreshToken');

    expect(secureStorage.setItem).toHaveBeenCalledWith('apex.refreshToken', 'refresh-novo');
    expect(stored).toBe('sealed-refresh');
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();

    await service.removeItem('apex.refreshToken');
    expect(secureStorage.removeItem).toHaveBeenCalledWith('apex.refreshToken');
  });

  it('usa plugin nativo ApexSecureStorage registrado via Capacitor 8 sem fallback em localStorage', async () => {
    spyOn(Capacitor, 'isNativePlatform').and.returnValue(true);
    const nativePlugin: jasmine.SpyObj<ApexSecureStoragePlugin> = jasmine.createSpyObj<ApexSecureStoragePlugin>(
      'ApexSecureStoragePlugin',
      ['getItem', 'setItem', 'removeItem']
    );
    nativePlugin.getItem.and.resolveTo({ value: 'keystore-secret' });
    nativePlugin.setItem.and.resolveTo({ ok: true });
    nativePlugin.removeItem.and.resolveTo({ ok: true });

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [{ provide: APEX_SECURE_STORAGE_PLUGIN, useValue: () => nativePlugin }]
    });
    service = TestBed.inject(SecureStorageService);

    await service.setItem('apex.refreshToken', 'android-refresh');
    const value = await service.getItem('apex.refreshToken');
    await service.removeItem('apex.refreshToken');

    expect(nativePlugin.setItem).toHaveBeenCalledWith({ key: 'apex.refreshToken', value: 'android-refresh' });
    expect(nativePlugin.getItem).toHaveBeenCalledWith({ key: 'apex.refreshToken' });
    expect(nativePlugin.removeItem).toHaveBeenCalledWith({ key: 'apex.refreshToken' });
    expect(value).toBe('keystore-secret');
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();
  });

  it('falha fechado no Capacitor nativo quando plugin ApexSecureStorage está indisponível ou UNIMPLEMENTED', async () => {
    spyOn(Capacitor, 'isNativePlatform').and.returnValue(true);
    spyOn(Capacitor, 'isPluginAvailable').and.returnValue(false);

    await expectAsync(service.setItem('apex.refreshToken', 'sem-plugin')).toBeRejectedWithError(
      /ApexSecureStorage nativo indisponível/
    );
    await expectAsync(service.getItem('apex.refreshToken')).toBeResolvedTo(null);
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();

    const unimplementedPlugin: jasmine.SpyObj<ApexSecureStoragePlugin> = jasmine.createSpyObj<ApexSecureStoragePlugin>(
      'ApexSecureStoragePlugin',
      ['getItem', 'setItem', 'removeItem']
    );
    const err = new CapacitorException('UNIMPLEMENTED', ExceptionCode.Unimplemented);
    unimplementedPlugin.setItem.and.rejectWith(err);
    unimplementedPlugin.getItem.and.rejectWith(err);
    unimplementedPlugin.removeItem.and.rejectWith(err);

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [{ provide: APEX_SECURE_STORAGE_PLUGIN, useValue: () => unimplementedPlugin }]
    });
    const unimplementedService = TestBed.inject(SecureStorageService);

    await expectAsync(unimplementedService.setItem('apex.refreshToken', 'sem-plugin')).toBeRejectedWithError(
      /ApexSecureStorage nativo indisponível/
    );
    await expectAsync(unimplementedService.getItem('apex.refreshToken')).toBeResolvedTo(null);
    await expectAsync(unimplementedService.removeItem('apex.refreshToken')).toBeResolved();
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();
  });
});
