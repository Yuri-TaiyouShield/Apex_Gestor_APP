import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { routes } from './app.routes';
import { ClientDetailPage } from './pages/clients/client-detail.page';
import { ClientFormPage } from './pages/clients/client-form.page';
import { ClientsListPage } from './pages/clients/clients-list.page';

describe('app.routes (clients sub-routes)', () => {
  it('resolve /clients/new antes de /clients/:id e aplica guardas RBAC coerentes com o backend', () => {
    const listRoute = routes.find((r) => r.path === 'clients');
    const newRoute = routes.find((r) => r.path === 'clients/new');
    const editRoute = routes.find((r) => r.path === 'clients/:id/edit');
    const detailRoute = routes.find((r) => r.path === 'clients/:id');

    expect(listRoute).toBeDefined();
    expect(newRoute).toBeDefined();
    expect(editRoute).toBeDefined();
    expect(detailRoute).toBeDefined();

    const newIndex = routes.indexOf(newRoute!);
    const detailIndex = routes.indexOf(detailRoute!);
    expect(newIndex).toBeLessThan(detailIndex);

    expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();
    expect(newRoute?.data?.['roles']).not.toContain('ROLE_VENDEDOR');
    expect(editRoute?.data?.['roles']).not.toContain('ROLE_CAIXA');
    expect(newRoute?.data?.['roles']).toContain('ROLE_SUPERVISOR');
    expect(detailRoute?.data?.['roles']).toContain('ROLE_VENDEDOR');
  });

  it('compila configuracao de router sem rotas invalidas nos lazy imports de Clientes', async () => {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes)]
    });
    const router = TestBed.inject(Router);
    expect(router.config.length).toBeGreaterThan(0);

    const listComp = await routes.find((r) => r.path === 'clients')?.loadComponent?.();
    const formComp = await routes.find((r) => r.path === 'clients/new')?.loadComponent?.();
    const detailComp = await routes.find((r) => r.path === 'clients/:id')?.loadComponent?.();

    expect(listComp).toBe(ClientsListPage);
    expect(formComp).toBe(ClientFormPage);
    expect(detailComp).toBe(ClientDetailPage);
  });
});
