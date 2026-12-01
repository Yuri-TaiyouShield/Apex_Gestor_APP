import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { routes } from './app.routes';
import { AuthService } from './core/auth.service';
import { APEX_NAV_ITEMS } from './core/feature-menu.config';
import { ClientDetailPage } from './pages/clients/client-detail.page';
import { ClientFormPage } from './pages/clients/client-form.page';
import { ClientsListPage } from './pages/clients/clients-list.page';
import { EntityDetailPage } from './pages/entity-detail.page';
import { EntityFormPage } from './pages/entity-form.page';
import { EntityListPage } from './pages/entity-list.page';
import { ExpenseDetailPage } from './pages/expenses/expense-detail.page';
import { ExpenseFormPage } from './pages/expenses/expense-form.page';
import { ExpensesListPage } from './pages/expenses/expenses-list.page';
import { PaymentConditionFormPage } from './pages/payment-condition-form.page';
import { PaymentConditionsPage } from './pages/payment-conditions.page';
import { ProductDetailPage } from './pages/products/product-detail.page';
import { ProductFormPage } from './pages/products/product-form.page';
import { ProductsListPage } from './pages/products/products-list.page';
import { SupplierDetailPage } from './pages/suppliers/supplier-detail.page';
import { SupplierFormPage } from './pages/suppliers/supplier-form.page';
import { SuppliersListPage } from './pages/suppliers/suppliers-list.page';
import { UserDetailPage } from './pages/users/user-detail.page';
import { UserFormPage } from './pages/users/user-form.page';
import { UsersListPage } from './pages/users/users-list.page';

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

  it('mantem ROLE_SUPERVISOR sincronizado entre Dashboard, menu Clientes CRM e AuthService', () => {
    const dashboardRoute = routes.find((r) => r.path === '');
    const clientMenuItem = APEX_NAV_ITEMS.find((item) => item.path === '/clients');
    const dashboardMenuItem = APEX_NAV_ITEMS.find((item) => item.path === '/');

    expect(dashboardRoute?.data?.['roles']).toContain('ROLE_SUPERVISOR');
    expect(dashboardMenuItem?.allowedRoles).toContain('ROLE_SUPERVISOR');
    expect(clientMenuItem?.allowedRoles).toContain('ROLE_SUPERVISOR');
    expect(clientMenuItem?.allowedRoles).toContain('ROLE_CONTADOR');

    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    const auth = TestBed.inject(AuthService);
    expect(auth.personaFromRoles(['ROLE_SUPERVISOR'])).toBe('gerente');
  });

  it('resolve /suppliers/new antes de /suppliers/:id e aplica guardas RBAC de Fornecedores', async () => {
    const listRoute = routes.find((r) => r.path === 'suppliers');
    const newRoute = routes.find((r) => r.path === 'suppliers/new');
    const editRoute = routes.find((r) => r.path === 'suppliers/:id/edit');
    const detailRoute = routes.find((r) => r.path === 'suppliers/:id');
    const supplierMenuItem = APEX_NAV_ITEMS.find((item) => item.path === '/suppliers');

    expect(listRoute).toBeDefined();
    expect(newRoute).toBeDefined();
    expect(editRoute).toBeDefined();
    expect(detailRoute).toBeDefined();
    expect(routes.indexOf(newRoute!)).toBeLessThan(routes.indexOf(detailRoute!));
    expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();

    expect(newRoute?.data?.['roles']).not.toContain('ROLE_FINANCEIRO');
    expect(editRoute?.data?.['roles']).not.toContain('ROLE_CONTADOR');
    expect(listRoute?.data?.['roles']).toContain('ROLE_CONTADOR');
    expect(detailRoute?.data?.['roles']).toContain('ROLE_DESPACHANTE');
    expect(supplierMenuItem?.allowedRoles).toContain('ROLE_CONTADOR');

    expect(await listRoute?.loadComponent?.()).toBe(SuppliersListPage);
    expect(await newRoute?.loadComponent?.()).toBe(SupplierFormPage);
    expect(await detailRoute?.loadComponent?.()).toBe(SupplierDetailPage);
  });

  it('resolve /products/new antes de /products/:id e diferencia ROLE_CAIXA vs ROLE_SUPERVISOR vs ROLE_DONO', async () => {
    const listRoute = routes.find((r) => r.path === 'products');
    const newRoute = routes.find((r) => r.path === 'products/new');
    const editRoute = routes.find((r) => r.path === 'products/:id/edit');
    const detailRoute = routes.find((r) => r.path === 'products/:id');
    const menuItem = APEX_NAV_ITEMS.find((item) => item.path === '/products');

    expect(listRoute).toBeDefined();
    expect(newRoute).toBeDefined();
    expect(editRoute).toBeDefined();
    expect(detailRoute).toBeDefined();
    expect(routes.indexOf(newRoute!)).toBeLessThan(routes.indexOf(detailRoute!));
    expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();

    expect(listRoute?.data?.['roles']).toContain('ROLE_CAIXA');
    expect(newRoute?.data?.['roles']).not.toContain('ROLE_SUPERVISOR');
    expect(editRoute?.data?.['roles']).toContain('ROLE_SUPERVISOR');
    expect(menuItem?.allowedRoles).toContain('ROLE_ESTOQUISTA');

    expect(await listRoute?.loadComponent?.()).toBe(ProductsListPage);
    expect(await newRoute?.loadComponent?.()).toBe(ProductFormPage);
    expect(await detailRoute?.loadComponent?.()).toBe(ProductDetailPage);
  });

  it('resolve /users/new antes de /users/:id e aplica segregacao USER_VIEW vs USER_MANAGE', async () => {
    const listRoute = routes.find((r) => r.path === 'users');
    const newRoute = routes.find((r) => r.path === 'users/new');
    const editRoute = routes.find((r) => r.path === 'users/:id/edit');
    const detailRoute = routes.find((r) => r.path === 'users/:id');
    const menuItem = APEX_NAV_ITEMS.find((item) => item.path === '/users');

    expect(listRoute).toBeDefined();
    expect(newRoute).toBeDefined();
    expect(editRoute).toBeDefined();
    expect(detailRoute).toBeDefined();
    expect(routes.indexOf(newRoute!)).toBeLessThan(routes.indexOf(detailRoute!));
    expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();

    expect(listRoute?.data?.['roles']).toContain('ROLE_GERENTE');
    expect(newRoute?.data?.['roles']).not.toContain('ROLE_GERENTE');
    expect(editRoute?.data?.['roles']).toContain('ROLE_ADMIN_MASTER');
    expect(menuItem?.allowedRoles).toContain('ROLE_GESTOR');

    expect(await listRoute?.loadComponent?.()).toBe(UsersListPage);
    expect(await newRoute?.loadComponent?.()).toBe(UserFormPage);
    expect(await detailRoute?.loadComponent?.()).toBe(UserDetailPage);
  });

  it('resolve /expenses/new antes de /expenses/:id preservando featureGuard FINANCIAL_CORE e RBAC', async () => {
    const listRoute = routes.find((r) => r.path === 'expenses');
    const newRoute = routes.find((r) => r.path === 'expenses/new');
    const editRoute = routes.find((r) => r.path === 'expenses/:id/edit');
    const detailRoute = routes.find((r) => r.path === 'expenses/:id');

    expect(listRoute).toBeDefined();
    expect(newRoute).toBeDefined();
    expect(editRoute).toBeDefined();
    expect(detailRoute).toBeDefined();
    expect(routes.indexOf(newRoute!)).toBeLessThan(routes.indexOf(detailRoute!));
    expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();
    expect(listRoute?.data?.['features']).toEqual(['FINANCIAL_CORE']);
    expect(newRoute?.data?.['features']).toEqual(['FINANCIAL_CORE']);

    expect(listRoute?.data?.['roles']).toContain('ROLE_CONTADOR');
    expect(newRoute?.data?.['roles']).not.toContain('ROLE_AUDITOR');
    expect(editRoute?.data?.['roles']).toContain('ROLE_FINANCEIRO');

    expect(await listRoute?.loadComponent?.()).toBe(ExpensesListPage);
    expect(await newRoute?.loadComponent?.()).toBe(ExpenseFormPage);
    expect(await detailRoute?.loadComponent?.()).toBe(ExpenseDetailPage);
  });

  it('resolve sub-rotas Tier B e Condicoes de Pagamento na ordem /new -> /:id/edit -> /:id com RBAC', async () => {
    for (const basePath of ['expense-types', 'payment-methods', 'categories', 'product-groups', 'menus', 'profiles']) {
      const listRoute = routes.find((r) => r.path === basePath);
      const newRoute = routes.find((r) => r.path === `${basePath}/new`);
      const editRoute = routes.find((r) => r.path === `${basePath}/:id/edit`);
      const detailRoute = routes.find((r) => r.path === `${basePath}/:id`);

      expect(listRoute).withContext(basePath).toBeDefined();
      expect(newRoute).withContext(`${basePath}/new`).toBeDefined();
      expect(editRoute).withContext(`${basePath}/:id/edit`).toBeDefined();
      expect(detailRoute).withContext(`${basePath}/:id`).toBeDefined();
      expect(routes.indexOf(newRoute!)).toBeLessThan(routes.indexOf(detailRoute!));
      expect(listRoute?.data?.['reuseOnQueryParams']).toBeTrue();

      expect(await listRoute?.loadComponent?.()).toBe(EntityListPage);
      expect(await newRoute?.loadComponent?.()).toBe(EntityFormPage);
      expect(await detailRoute?.loadComponent?.()).toBe(EntityDetailPage);
    }

    const pcList = routes.find((r) => r.path === 'payment-conditions');
    const pcNew = routes.find((r) => r.path === 'payment-conditions/new');
    const pcEdit = routes.find((r) => r.path === 'payment-conditions/:id/edit');
    expect(pcList?.data?.['reuseOnQueryParams']).toBeTrue();
    expect(pcNew?.data?.['roles']).not.toContain('ROLE_AUDITOR');
    expect(await pcList?.loadComponent?.()).toBe(PaymentConditionsPage);
    expect(await pcNew?.loadComponent?.()).toBe(PaymentConditionFormPage);
    expect(await pcEdit?.loadComponent?.()).toBe(PaymentConditionFormPage);
  });
});
