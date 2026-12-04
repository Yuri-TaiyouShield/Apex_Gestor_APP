import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';

import { AuthService } from './auth.service';
import { PdvDraftStateService } from './pdv-draft-state.service';
import { SessionService } from './session.service';
import { DialogService } from './ui/dialog.service';
import { WorkspaceTabsService } from './workspace-tabs.service';

describe('WorkspaceTabsService', () => {
  let service: WorkspaceTabsService;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let router: Router;
  let pdvDraft: PdvDraftStateService;

  beforeEach(() => {
    localStorage.clear();
    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(false);

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: DialogService, useValue: dialogSpy },
        { provide: AuthService, useValue: { user: () => ({ login: 'vendedor1', usuarioId: 5 }) } },
        SessionService
      ]
    });

    router = TestBed.inject(Router);
    spyOn(router, 'navigateByUrl').and.resolveTo(true);
    service = TestBed.inject(WorkspaceTabsService);
    pdvDraft = TestBed.inject(PdvDraftStateService);
  });

  it('abre multiplas abas internas e retorna para a aba pai do PDV apos criar cliente', () => {
    const posTab = service.openTab('/pos');
    service.openChildTab('/clients/new', { q: 'abc', page: 1 }, { title: 'Novo cliente' });

    expect(service.tabs().length).toBe(2);
    const childTab = service.tabs()[1];
    expect(childTab.parentTabId).toBe(posTab.id);

    let receivedEntity: string | undefined;
    service.entityMutated$.subscribe((ev) => {
      receivedEntity = ev.entity;
    });

    const returned = service.completeChildTabAndReturn(posTab.id, 'clients', { idCliente: 77, nomeRazao: 'Yuri Teste' });
    expect(returned).toBeTrue();
    expect(receivedEntity).toBe('clients');
    expect(service.tabs().length).toBe(1);
    expect(service.activeTabId()).toBe(posTab.id);
  });

  it('alerta quando aba possui alteracoes nao salvas e preserva/limpa rascunho conforme confirmacao', async () => {
    const posTab = service.openTab('/pos');
    pdvDraft.saveDraft({ observacao: 'Venda em andamento', items: [{ produtoId: 1, quantidade: 1, descontoTipo: 'NENHUM', descontoPercentual: 0, descontoValor: 0 }] });
    service.setTabDirtyByPath('/pos', true);
    expect(service.dirtyTabsCount()).toBe(1);

    dialogSpy.confirm.and.resolveTo(false);
    const closedFirst = await service.closeTab(posTab.id);
    expect(closedFirst).toBeFalse();
    expect(service.tabs().length).toBe(1);
    expect(pdvDraft.hasDirtyDraft()).toBeTrue();

    dialogSpy.confirm.and.resolveTo(true);
    const closedSecond = await service.closeTab(posTab.id);
    expect(closedSecond).toBeTrue();
    expect(service.tabs().length).toBe(0);
    expect(pdvDraft.hasDirtyDraft()).toBeFalse();
  });

  it('ignora rotas excluidas no syncFromNavigation e resolve metadados para diversas rotas', () => {
    expect(service.syncFromNavigation('/login')).toBeNull();
    expect(service.syncFromNavigation('/store')).toBeNull();
    expect(service.syncFromNavigation('/store/12')).toBeNull();
    expect(service.syncFromNavigation('/cart')).toBeNull();
    expect(service.syncFromNavigation('/checkout')).toBeNull();

    const home = service.syncFromNavigation('');
    expect(home?.routePath).toBe('/');
    expect(home?.closable).toBeFalse();

    const again = service.syncFromNavigation('/');
    expect(again?.id).toBe(home?.id);

    const routes = [
      'clients/new?sourceTab=tab:/',
      '/clients/10/edit',
      '/clients/10',
      '/products/new',
      '/products/55',
      '/suppliers',
      '/cashier',
      '/sales-history',
      '/invoice-entry',
      '/settings',
      '/clients',
      '/rota-customizada'
    ];
    for (const r of routes) {
      const tab = service.syncFromNavigation(r);
      expect(tab).not.toBeNull();
    }
    expect(service.activeTab()?.routePath).toBe('/rota-customizada');
  });

  it('atualiza aba existente no openTab, alterna ativacao, marca dirty e fecha com fallback', async () => {
    expect(await service.closeTab('tab:/inexistente')).toBeFalse();
    service.activateTab('tab:/inexistente');

    const t1 = service.openTab('/clients');
    const t2 = service.openTab('/products');
    const t3 = service.openTab('/suppliers', { fromCurrentAsParent: true });
    expect(t3.parentTabId).toBe(t2.id);

    // Reabre aba existente atualizando titulo e parent
    const t1Reopened = service.openTab('/clients', { title: 'Clientes VIP', icon: 'star', fromCurrentAsParent: true });
    expect(t1Reopened.id).toBe(t1.id);
    expect(service.activeTab()?.title).toBe('Clientes VIP');

    // Fecha aba nao ativa sem alterar aba ativa
    service.setTabDirty(t2.id, true);
    expect(await service.closeTab(t2.id, true)).toBeTrue();
    expect(service.activeTabId()).toBe(t1.id);

    // Ativa t3 (que tinha parent t2, ja fechado) e fecha usando fallback
    service.activateTab(t3.id);
    expect(await service.closeTab(t3.id)).toBeTrue();
    expect(service.activeTabId()).toBe(t1.id);

    // openChildTab sem aba ativa e completeChildTabAndReturn sem pai
    service.resetAll();
    service.openChildTab('/products/new');
    expect(service.completeChildTabAndReturn(null, 'products')).toBeFalse();
    expect(service.completeChildTabAndReturn('tab:/nao-existe', 'products')).toBeFalse();

    service.resetAll();
    const onlyTab = service.openTab('/clients');
    expect(service.completeChildTabAndReturn(onlyTab.id, 'clients')).toBeTrue();
    expect(service.tabs().length).toBe(1);
  });

  it('limpa todas as abas ao receber eventos globais de auth e troca de filial', () => {
    service.openTab('/clients');
    expect(service.tabs().length).toBe(1);
    window.dispatchEvent(new Event('apex-auth-cleared'));
    expect(service.tabs().length).toBe(0);

    service.openTab('/products');
    expect(service.tabs().length).toBe(1);
    window.dispatchEvent(new Event('apex-filial-changed'));
    expect(service.tabs().length).toBe(0);
  });
});
