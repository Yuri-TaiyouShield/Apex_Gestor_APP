import { inject } from '@angular/core';
import { CanDeactivateFn } from '@angular/router';

import { DialogService } from '../ui/dialog.service';

export interface HasUnsavedChanges {
  hasUnsavedChanges(): boolean | Promise<boolean>;
}

export const unsavedChangesGuard: CanDeactivateFn<HasUnsavedChanges> = async (component) => {
  const dialog = inject(DialogService);
  if (!component || typeof component.hasUnsavedChanges !== 'function') {
    return true;
  }
  const hasDirty = await component.hasUnsavedChanges();
  if (!hasDirty) {
    return true;
  }
  return dialog.confirm({
    title: 'Descartar alterações não salvas?',
    message: 'Existem alterações pendentes neste orçamento que serão perdidas se você sair agora.',
    confirmLabel: 'Sair sem salvar',
    cancelLabel: 'Continuar editando',
    tone: 'warning'
  });
};
