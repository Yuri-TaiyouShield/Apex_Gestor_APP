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
    service.openChildTab('/clients/new', {}, { title: 'Novo cliente' });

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
});
