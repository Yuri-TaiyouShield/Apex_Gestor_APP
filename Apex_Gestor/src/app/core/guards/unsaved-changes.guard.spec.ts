import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';

import { DialogService } from '../ui/dialog.service';
import { HasUnsavedChanges, unsavedChangesGuard } from './unsaved-changes.guard';

describe('unsavedChangesGuard', () => {
  const dummyRoute = {} as ActivatedRouteSnapshot;
  const dummyState = {} as RouterStateSnapshot;

  it('allows navigation immediately when component has no unsaved changes', async () => {
    const dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    TestBed.configureTestingModule({
      providers: [{ provide: DialogService, useValue: dialogSpy }]
    });

    const cleanComponent: HasUnsavedChanges = { hasUnsavedChanges: () => false };
    const result = await TestBed.runInInjectionContext(() =>
      unsavedChangesGuard(cleanComponent, dummyRoute, dummyState, dummyState)
    );

    expect(result).toBeTrue();
    expect(dialogSpy.confirm).not.toHaveBeenCalled();
  });

  it('asks confirmation via DialogService when component has unsaved changes', async () => {
    const dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(false);
    TestBed.configureTestingModule({
      providers: [{ provide: DialogService, useValue: dialogSpy }]
    });

    const dirtyComponent: HasUnsavedChanges = { hasUnsavedChanges: () => true };
    const blocked = await TestBed.runInInjectionContext(() =>
      unsavedChangesGuard(dirtyComponent, dummyRoute, dummyState, dummyState)
    );
    expect(blocked).toBeFalse();
    expect(dialogSpy.confirm).toHaveBeenCalledTimes(1);

    dialogSpy.confirm.and.resolveTo(true);
    const allowed = await TestBed.runInInjectionContext(() =>
      unsavedChangesGuard(dirtyComponent, dummyRoute, dummyState, dummyState)
    );
    expect(allowed).toBeTrue();
  });
});
