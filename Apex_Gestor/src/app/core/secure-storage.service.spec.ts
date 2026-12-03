import { TestBed } from '@angular/core/testing';
import { Capacitor } from '@capacitor/core';

import { SecureStorageService } from './secure-storage.service';

describe('SecureStorageService', () => {
  let service: SecureStorageService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
    service = TestBed.inject(SecureStorageService);
  });

  afterEach(() => {
    delete window.apexDesktop;
    const cap = Capacitor as unknown as { Plugins?: Record<string, unknown> };
    if (cap.Plugins) {
      delete cap.Plugins['ApexSecureStorage'];
    }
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

  it('usa plugin nativo ApexSecureStorage no Capacitor Android sem fallback em localStorage', async () => {
    spyOn(Capacitor, 'isNativePlatform').and.returnValue(true);
    const nativePlugin = {
      getItem: jasmine.createSpy('getItem').and.resolveTo({ value: 'keystore-secret' }),
      setItem: jasmine.createSpy('setItem').and.resolveTo({ ok: true }),
      removeItem: jasmine.createSpy('removeItem').and.resolveTo({ ok: true })
    };
    (Capacitor as unknown as { Plugins: Record<string, unknown> }).Plugins = {
      ApexSecureStorage: nativePlugin
    };

    await service.setItem('apex.refreshToken', 'android-refresh');
    const value = await service.getItem('apex.refreshToken');
    await service.removeItem('apex.refreshToken');

    expect(nativePlugin.setItem).toHaveBeenCalledWith({ key: 'apex.refreshToken', value: 'android-refresh' });
    expect(nativePlugin.getItem).toHaveBeenCalledWith({ key: 'apex.refreshToken' });
    expect(nativePlugin.removeItem).toHaveBeenCalledWith({ key: 'apex.refreshToken' });
    expect(value).toBe('keystore-secret');
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();
  });

  it('falha fechado no Capacitor nativo quando plugin ApexSecureStorage está indisponível', async () => {
    spyOn(Capacitor, 'isNativePlatform').and.returnValue(true);
    (Capacitor as unknown as { Plugins: Record<string, unknown> }).Plugins = {};

    await expectAsync(service.setItem('apex.refreshToken', 'sem-plugin')).toBeRejectedWithError(
      /ApexSecureStorage nativo indisponível/
    );
    await expectAsync(service.getItem('apex.refreshToken')).toBeResolvedTo(null);
    expect(localStorage.getItem('apex.refreshToken')).toBeNull();
  });
});
