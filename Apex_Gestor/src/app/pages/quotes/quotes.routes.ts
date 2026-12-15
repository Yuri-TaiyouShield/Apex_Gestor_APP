import { Routes } from '@angular/router';

import { roleGuard } from '../../core/auth.guard';
import { unsavedChangesGuard } from '../../core/guards/unsaved-changes.guard';
import { QUOTE_VIEW_ROLES, QUOTE_WRITE_ROLES } from './quotes.constants';

export const QUOTES_ROUTES: Routes = [
  {
    path: '',
    title: 'Orçamentos',
    canActivate: [roleGuard],
    data: { reuseOnQueryParams: true, roles: QUOTE_VIEW_ROLES },
    loadComponent: () => import('./quotes-list.page').then((m) => m.QuotesListPage)
  },
  {
    path: 'new',
    title: 'Novo orçamento',
    canActivate: [roleGuard],
    canDeactivate: [unsavedChangesGuard],
    data: { mode: 'create', roles: QUOTE_WRITE_ROLES },
    loadComponent: () => import('./quote-form.page').then((m) => m.QuoteFormPage)
  },
  {
    path: ':id/edit',
    title: 'Editar orçamento',
    canActivate: [roleGuard],
    canDeactivate: [unsavedChangesGuard],
    data: { mode: 'edit', roles: QUOTE_WRITE_ROLES },
    loadComponent: () => import('./quote-form.page').then((m) => m.QuoteFormPage)
  },
  {
    path: ':id',
    title: 'Detalhes do orçamento',
    canActivate: [roleGuard],
    data: { mode: 'detail', roles: QUOTE_VIEW_ROLES },
    loadComponent: () => import('./quote-detail.page').then((m) => m.QuoteDetailPage)
  }
];
