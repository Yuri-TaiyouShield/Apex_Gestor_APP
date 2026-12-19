import { Component } from '@angular/core';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  albumsOutline,
  alertCircleOutline,
  banOutline,
  barChartOutline,
  checkmarkCircleOutline,
  checkmarkDoneOutline,
  chevronBackOutline,
  chevronDownOutline,
  chevronForwardOutline,
  chevronUpOutline,
  closeOutline,
  createOutline,
  ellipsisVerticalOutline,
  eyeOutline,
  pieChartOutline,
  returnDownBackOutline,
  searchOutline,
  swapVerticalOutline,
  trashOutline,
  trendingUpOutline
} from 'ionicons/icons';

import { DialogService } from '../../core/ui/dialog.service';
import {
  ApexBreadcrumb,
  ApexChartPoint,
  ApexChartSlice,
  ApexComparisonBarsChartComponent,
  ApexDataTableComponent,
  ApexDialogHostComponent,
  ApexDonutChartComponent,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexFilterBarComponent,
  ApexForecastRangeChartComponent,
  ApexForecastRangePoint,
  ApexFormActionsComponent,
  ApexFormSectionComponent,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexPaginationComponent,
  ApexRecordActionsComponent,
  ApexSearchBarComponent,
  ApexStatusBadgeComponent,
  ApexTableColumn,
  ApexTrendChartComponent,
  ApexTrendChartMode
} from './index';

@Component({
  standalone: true,
  imports: [ApexStatusBadgeComponent, ApexEmptyStateComponent],
  template: `
    <apex-status-badge tone="success">Aprovado</apex-status-badge>
    <apex-empty-state
      title="Sem pedidos"
      description="Crie um pedido para visualizar os indicadores."
    >
      <button type="button" class="retry-btn">Atualizar</button>
    </apex-empty-state>
  `
})
class BasicUiHostComponent {}

@Component({
  standalone: true,
  imports: [ApexPageHeaderComponent],
  template: `
    <apex-page-header
      kicker="Operação"
      title="Dashboard Executivo"
      subtitle="Indicadores em tempo real"
      [breadcrumbs]="breadcrumbs"
    >
      <button type="button">Nova venda</button>
    </apex-page-header>
  `
})
class HeaderHostComponent {
  breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Dashboard' }
  ];
}

describe('Design System UI & Declarative SVG Charts', () => {
  beforeAll(() => {
    addIcons({
      'albums-outline': albumsOutline,
      'alert-circle-outline': alertCircleOutline,
      'ban-outline': banOutline,
      'bar-chart-outline': barChartOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'chevron-back-outline': chevronBackOutline,
      'chevron-down-outline': chevronDownOutline,
      'chevron-forward-outline': chevronForwardOutline,
      'chevron-up-outline': chevronUpOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'ellipsis-vertical-outline': ellipsisVerticalOutline,
      'eye-outline': eyeOutline,
      'pie-chart-outline': pieChartOutline,
      'return-down-back-outline': returnDownBackOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'trash-outline': trashOutline,
      'trending-up-outline': trendingUpOutline
    });
  });

  it('renderiza ApexStatusBadgeComponent e ApexEmptyStateComponent com projeção de conteúdo', () => {
    TestBed.configureTestingModule({
      imports: [BasicUiHostComponent]
    });
    const fixture = TestBed.createComponent(BasicUiHostComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const badge = el.querySelector('apex-status-badge .badge');
    expect(badge?.classList.contains('tone-success')).toBeTrue();
    expect(badge?.textContent?.trim()).toBe('Aprovado');

    const empty = el.querySelector('apex-empty-state .empty-box');
    expect(empty?.textContent).toContain('Sem pedidos');
    expect(empty?.querySelector('.retry-btn')?.textContent).toBe('Atualizar');
  });

  it('renderiza ApexPageHeaderComponent com breadcrumbs estruturais e ações', () => {
    TestBed.configureTestingModule({
      imports: [HeaderHostComponent],
      providers: [provideRouter([])]
    });
    const fixture = TestBed.createComponent(HeaderHostComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('h1')?.textContent).toBe('Dashboard Executivo');
    expect(el.querySelector('.breadcrumbs a')?.textContent).toBe('Início');
    expect(el.querySelector('[aria-current="page"]')?.textContent).toBe('Dashboard');
    expect(el.querySelector('.head-actions button')?.textContent).toBe('Nova venda');
  });

  it('renderiza ApexKpiCardComponent com sparkline SVG e estado de loading com skeleton', () => {
    TestBed.configureTestingModule({
      imports: [ApexKpiCardComponent]
    });
    const fixture = TestBed.createComponent(ApexKpiCardComponent);
    fixture.componentRef.setInput('label', 'Vendas Totais');
    fixture.componentRef.setInput('value', 'R$ 12.400,00');
    fixture.componentRef.setInput('hint', '+8,2% no período');
    fixture.componentRef.setInput('hintTone', 'positive');
    fixture.componentRef.setInput('sparkline', [100, 140, 125, 180]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.kpi-value')?.textContent).toBe('R$ 12.400,00');
    expect(el.querySelector('apex-sparkline-chart svg path')).not.toBeNull();

    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();

    expect(el.querySelector('.kpi-value')).toBeNull();
    expect(el.querySelectorAll('apex-skeleton').length).toBe(2);
  });

  it('renderiza ApexTrendChartComponent em modos area/line/bar, tooltip interativa e tabela acessível', () => {
    const samplePoints: ApexChartPoint[] = [
      { label: 'Seg', value: 120, hint: '3 pedidos' },
      { label: 'Ter', value: 240, hint: '5 pedidos' },
      { label: 'Qua', value: 180, hint: '4 pedidos' }
    ];

    TestBed.configureTestingModule({
      imports: [ApexTrendChartComponent]
    });
    const fixture = TestBed.createComponent(ApexTrendChartComponent);
    fixture.componentRef.setInput('ariaTitle', 'Vendas semanais');
    fixture.componentRef.setInput('points', samplePoints);
    fixture.componentRef.setInput('mode', 'area' as ApexTrendChartMode);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('svg path').length).toBe(2);
    expect(el.querySelectorAll('table.apex-sr-only tbody tr').length).toBe(3);

    const pills = el.querySelectorAll<HTMLButtonElement>('.point-pill');
    expect(pills.length).toBe(3);
    pills[1].dispatchEvent(new FocusEvent('focus'));
    fixture.detectChanges();

    const tooltip = el.querySelector('.chart-tooltip');
    expect(tooltip?.textContent).toContain('Ter');
    expect(tooltip?.textContent).toContain('240');
    expect(tooltip?.textContent).toContain('5 pedidos');

    fixture.componentRef.setInput('mode', 'bar' as ApexTrendChartMode);
    fixture.detectChanges();
    expect(el.querySelectorAll('svg rect.chart-bar').length).toBe(3);

    fixture.componentRef.setInput('mode', 'line' as ApexTrendChartMode);
    fixture.detectChanges();
    expect(el.querySelectorAll('svg path').length).toBe(1);

    fixture.componentRef.setInput('points', []);
    fixture.detectChanges();
    expect(el.querySelector('apex-empty-state')).not.toBeNull();

    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();
    expect(el.querySelector('.chart-skeleton apex-skeleton')).not.toBeNull();
  });

  it('renderiza ApexDonutChartComponent em variantes donut e pie com legenda focável', () => {
    const slices: ApexChartSlice[] = [
      { label: 'PIX', value: 600 },
      { label: 'Crédito', value: 400 }
    ];

    TestBed.configureTestingModule({
      imports: [ApexDonutChartComponent]
    });
    const fixture = TestBed.createComponent(ApexDonutChartComponent);
    fixture.componentRef.setInput('ariaTitle', 'Formas de pagamento');
    fixture.componentRef.setInput('centerLabel', 'Receita');
    fixture.componentRef.setInput('slices', slices);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.donut-center strong')?.textContent).toBe('1.000');
    expect(el.querySelector('.donut-center span')?.textContent).toBe('Receita');
    expect(el.querySelectorAll('table.apex-sr-only tbody tr').length).toBe(2);

    const legendButtons = el.querySelectorAll<HTMLButtonElement>('.legend-row');
    legendButtons[0].dispatchEvent(new FocusEvent('focus'));
    fixture.detectChanges();
    expect(el.querySelector('.donut-center strong')?.textContent).toBe('60%');
    expect(el.querySelector('.donut-center span')?.textContent).toBe('PIX');

    fixture.componentRef.setInput('variant', 'pie');
    fixture.detectChanges();
    expect(el.querySelectorAll('svg path.donut-ring').length).toBe(2);
    expect(el.querySelector('.donut-center')).toBeNull();

    fixture.componentRef.setInput('slices', []);
    fixture.detectChanges();
    expect(el.querySelector('apex-empty-state')).not.toBeNull();

    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();
    expect(el.querySelector('apex-skeleton')).not.toBeNull();
  });

  it('trata rótulos duplicados, NaN/Infinity, valores baixos e barras zeradas com acessibilidade', () => {
    TestBed.configureTestingModule({
      imports: [ApexTrendChartComponent, ApexDonutChartComponent]
    });
    const trendFixture = TestBed.createComponent(ApexTrendChartComponent);
    trendFixture.componentRef.setInput('tone', 'amber');
    trendFixture.componentRef.setInput('mode', 'bar');
    trendFixture.componentRef.setInput('points', [
      { label: 'Dia', value: 0 },
      { label: 'Dia', value: 2 },
      { label: 'Inválido', value: Number.NaN }
    ]);
    trendFixture.detectChanges();

    const trendEl = trendFixture.nativeElement as HTMLElement;
    expect(trendEl.querySelector('.point-strip')?.getAttribute('role')).toBe('group');
    const bars = trendEl.querySelectorAll('svg rect.chart-bar');
    expect(bars.length).toBe(2);
    expect(bars[0].getAttribute('height')).toBe('0');
    expect(bars[0].getAttribute('y')).toBe(String(trendFixture.componentInstance.baselineY));
    const yTickLabels = Array.from(trendEl.querySelectorAll('svg text')).map((node) => node.textContent?.trim());
    expect(yTickLabels.length).toBeGreaterThanOrEqual(5);

    const donutFixture = TestBed.createComponent(ApexDonutChartComponent);
    donutFixture.componentRef.setInput('slices', [
      { label: 'Item', value: 10 },
      { label: 'Item', value: 30 },
      { label: 'Ignorar', value: Number.POSITIVE_INFINITY }
    ]);
    donutFixture.detectChanges();

    const donutEl = donutFixture.nativeElement as HTMLElement;
    expect(donutEl.querySelector('.donut-legend')?.getAttribute('role')).toBe('group');
    expect(donutEl.querySelectorAll('.legend-row').length).toBe(2);
    expect(donutEl.querySelector('.donut-center strong')?.textContent).toBe('40');
  });

  it('omite aria-describedby quando mensagem está vazia e mantém foco preso por Tab no ApexDialogHostComponent', async () => {
    TestBed.configureTestingModule({
      imports: [ApexDialogHostComponent]
    });
    const fixture = TestBed.createComponent(ApexDialogHostComponent);
    const dialog = TestBed.inject(DialogService);
    fixture.detectChanges();

    const promptPromise = dialog.prompt({
      title: 'Código rápido',
      label: 'Código',
      message: '',
      required: false
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const card = el.querySelector<HTMLElement>('.dialog-card');
    expect(card?.getAttribute('aria-describedby')).toBeNull();

    const buttons = el.querySelectorAll<HTMLButtonElement>('.dialog-footer button');
    const confirmBtn = buttons[buttons.length - 1];
    confirmBtn.focus();
    const inputEl = el.querySelector<HTMLInputElement>('.dialog-field input');

    card?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true }));
    expect(document.activeElement).toBe(inputEl);

    card?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true, bubbles: true }));
    expect(document.activeElement).toBe(confirmBtn);

    dialog.cancel();
    await expectAsync(promptPromise).toBeResolvedTo(null);
  });

  it('renderiza ApexDialogHostComponent com validação de prompt, submissão e fechamento via Escape', async () => {
    TestBed.configureTestingModule({
      imports: [ApexDialogHostComponent]
    });
    const fixture = TestBed.createComponent(ApexDialogHostComponent);
    const dialog = TestBed.inject(DialogService);
    fixture.detectChanges();

    const confirmPromise = dialog.confirm({
      title: 'Confirmar ação',
      message: 'Deseja prosseguir?',
      tone: 'warning'
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.dialog-card')?.getAttribute('role')).toBe('alertdialog');

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    await expectAsync(confirmPromise).toBeResolvedTo(false);
    expect(el.querySelector('.dialog-card')).toBeNull();

    const promptPromise = dialog.prompt({
      title: 'Identificação',
      label: 'Código',
      required: true,
      requiredMessage: 'Código obrigatório'
    });
    fixture.detectChanges();

    const submitButton = el.querySelector<HTMLButtonElement>('.dialog-footer button:last-child');
    submitButton?.click();
    fixture.detectChanges();
    expect(el.querySelector('.dialog-error')?.textContent).toBe('Código obrigatório');

    dialog.updatePromptValue('  APX-99  ');
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('.dialog-footer button:last-child')?.click();
    fixture.detectChanges();

    await expectAsync(promptPromise).toBeResolvedTo('APX-99');
  });

  it('renderiza ApexComparisonBarsChartComponent com grupos Orçado x Realizado x Projetado e tabela acessível', () => {
    TestBed.configureTestingModule({
      imports: [ApexComparisonBarsChartComponent]
    });
    const fixture = TestBed.createComponent(ApexComparisonBarsChartComponent);
    fixture.componentRef.setInput('items', [
      { label: 'nov/26', orcado: 10000, realizado: 8500, projetado: 9800 },
      { label: 'dez/26', orcado: 12000, realizado: 0, projetado: 12000 }
    ]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('svg .bar-group').length).toBe(2);
    expect(el.querySelectorAll('table.apex-sr-only tbody tr').length).toBe(2);
  });

  it('renderiza ApexSearchBarComponent com debounce e limpeza de pesquisa', fakeAsync(() => {
    TestBed.configureTestingModule({
      imports: [ApexSearchBarComponent]
    });
    const fixture = TestBed.createComponent(ApexSearchBarComponent);
    const emitted: string[] = [];
    fixture.componentInstance.valueChange.subscribe((val) => emitted.push(val));
    fixture.componentRef.setInput('debounceMs', 150);
    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const inputEl = el.querySelector('input') as HTMLInputElement;
    inputEl.value = 'Aurora';
    inputEl.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(emitted).toEqual([]);
    tick(150);
    expect(emitted).toEqual(['Aurora']);

    const clearBtn = el.querySelector('.clear-btn') as HTMLButtonElement;
    clearBtn.click();
    fixture.detectChanges();
    expect(emitted).toEqual(['Aurora', '']);
  }));

  it('renderiza ApexFilterBarComponent com contadores, selecao de status e limpar filtros', () => {
    TestBed.configureTestingModule({
      imports: [ApexFilterBarComponent]
    });
    const fixture = TestBed.createComponent(ApexFilterBarComponent);
    const statuses: string[] = [];
    let resetCount = 0;
    fixture.componentInstance.statusChange.subscribe((s) => statuses.push(s));
    fixture.componentInstance.resetFilters.subscribe(() => {
      resetCount += 1;
    });
    fixture.componentRef.setInput('status', 'active');
    fixture.componentRef.setInput('options', [
      { value: 'all', label: 'Todos', count: 10 },
      { value: 'active', label: 'Ativos', count: 8 },
      { value: 'inactive', label: 'Inativos', count: 2 }
    ]);
    fixture.componentRef.setInput('totalCount', 10);
    fixture.componentRef.setInput('filteredCount', 8);
    fixture.componentRef.setInput('hasActiveFilters', true);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const buttons = el.querySelectorAll<HTMLButtonElement>('.filter-pill');
    expect(buttons.length).toBe(3);
    expect(buttons[1].getAttribute('aria-pressed')).toBe('true');

    buttons[2].click();
    expect(statuses).toEqual(['inactive']);

    const resetBtn = el.querySelector('.reset-btn') as HTMLButtonElement;
    resetBtn.click();
    expect(resetCount).toBe(1);
  });

  it('renderiza ApexDataTableComponent com templates customizados, ordenacao, skeleton e empty state', () => {
    @Component({
      standalone: true,
      imports: [ApexDataTableComponent],
      template: `
        <apex-data-table
          [columns]="columns"
          [rows]="rows"
          rowKey="id"
          [loading]="loading"
          [sortKey]="sortKey"
          [sortDirection]="sortDirection"
          (sortChange)="onSort($event)"
        >
          <ng-template #cell let-row let-column="column">
            <span class="custom-cell">{{ column.key }}:{{ row[column.key] }}</span>
          </ng-template>
          <ng-template #actions let-row>
            <button type="button" class="row-act">{{ row.id }}</button>
          </ng-template>
        </apex-data-table>
      `
    })
    class TableHostComponent {
      columns: ApexTableColumn[] = [
        { key: 'nome', label: 'Nome', sortable: true },
        { key: 'total', label: 'Total', format: 'currency', align: 'right' }
      ];
      rows: Array<{ id: number; nome: string; total: number }> = [
        { id: 1, nome: 'Cliente Um', total: 100 }
      ];
      loading = false;
      sortKey: string | null = 'nome';
      sortDirection: 'asc' | 'desc' = 'asc';
      lastSort: { key: string; direction: 'asc' | 'desc' } | null = null;

      onSort(ev: { key: string; direction: 'asc' | 'desc' }): void {
        this.lastSort = ev;
      }
    }

    TestBed.configureTestingModule({
      imports: [TableHostComponent]
    });
    const fixture = TestBed.createComponent(TableHostComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('.custom-cell').length).toBe(2);
    expect(el.querySelector('.row-act')?.textContent?.trim()).toBe('1');

    const sortBtn = el.querySelector('.sort-btn') as HTMLButtonElement;
    sortBtn.click();
    expect(fixture.componentInstance.lastSort).toEqual({ key: 'nome', direction: 'desc' });

    fixture.componentInstance.loading = true;
    fixture.detectChanges();
    expect(el.querySelectorAll('apex-skeleton').length).toBeGreaterThan(0);

    fixture.componentInstance.loading = false;
    fixture.componentInstance.rows = [];
    fixture.detectChanges();
    expect(el.querySelector('apex-empty-state')).not.toBeNull();
  });

  it('renderiza ApexPaginationComponent com intervalo, troca de pagina e pageSize', () => {
    TestBed.configureTestingModule({
      imports: [ApexPaginationComponent]
    });
    const fixture = TestBed.createComponent(ApexPaginationComponent);
    const pages: number[] = [];
    const sizes: number[] = [];
    fixture.componentInstance.pageChange.subscribe((p) => pages.push(p));
    fixture.componentInstance.pageSizeChange.subscribe((s) => sizes.push(s));
    fixture.componentRef.setInput('page', 2);
    fixture.componentRef.setInput('pageSize', 20);
    fixture.componentRef.setInput('totalItems', 45);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('21–40');
    expect(el.textContent).toContain('45');
    expect(el.textContent).toContain('Página 2 de 3');

    const nextBtn = el.querySelector('[aria-label="Próxima página"]') as HTMLButtonElement;
    nextBtn.click();
    expect(pages).toEqual([3]);

    const selectEl = el.querySelector('select') as HTMLSelectElement;
    selectEl.value = '50';
    selectEl.dispatchEvent(new Event('change'));
    expect(sizes).toEqual([50]);
  });

  it('renderiza ApexRecordActionsComponent respeitando permissoes, lock LGPD e menu tres pontos', () => {
    TestBed.configureTestingModule({
      imports: [ApexRecordActionsComponent]
    });
    const fixture = TestBed.createComponent(ApexRecordActionsComponent);
    const events: string[] = [];
    fixture.componentInstance.viewed.subscribe(() => events.push('view'));
    fixture.componentInstance.edited.subscribe(() => events.push('edit'));
    fixture.componentInstance.toggledStatus.subscribe(() => events.push('toggle'));
    fixture.componentInstance.extraAction.subscribe((id) => events.push(`extra:${id}`));
    fixture.componentRef.setInput('recordLabel', 'João Silva');
    fixture.componentRef.setInput('compactMenu', true);
    fixture.componentRef.setInput('isActive', false);
    fixture.componentRef.setInput('extraActions', [{ id: 'lgpd', label: 'Exportar LGPD' }]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[aria-label="Visualizar João Silva"]')).not.toBeNull();
    expect(el.querySelector('[aria-label="Editar João Silva"]')).not.toBeNull();

    const moreBtn = el.querySelector('[aria-label="Mais ações para João Silva"]') as HTMLButtonElement;
    moreBtn.click();
    fixture.detectChanges();

    const menuItems = Array.from(el.querySelectorAll<HTMLButtonElement>('[role="menuitem"]'));
    expect(menuItems.map((b) => b.textContent?.trim())).toEqual(['Reativar', 'Exportar LGPD']);

    const menuEl = el.querySelector('.actions-menu') as HTMLElement;
    menuItems[0].focus();
    menuEl.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));
    expect(document.activeElement).toBe(menuItems[1]);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    expect(el.querySelector('.actions-menu')).toBeNull();

    moreBtn.click();
    fixture.detectChanges();
    (el.querySelector('[role="menuitem"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(events).toEqual(['toggle']);

    fixture.componentRef.setInput('isLocked', true);
    fixture.detectChanges();
    expect(el.querySelector('[aria-label="Editar João Silva"]')).toBeNull();
    expect(el.querySelector('[aria-label="Visualizar João Silva"]')).not.toBeNull();
  });

  it('renderiza ApexFormSectionComponent, ApexFormActionsComponent e ApexErrorSummaryComponent', () => {
    @Component({
      standalone: true,
      imports: [ApexFormSectionComponent, ApexFormActionsComponent, ApexErrorSummaryComponent],
      template: `
        <apex-error-summary
          [message]="errMsg"
          [errors]="errList"
          traceId="tr-99"
        />
        <apex-form-section step="1" title="Identificação" description="Dados principais">
          <div class="field-slot">Campo</div>
        </apex-form-section>
        <apex-form-actions
          submitLabel="Salvar cliente"
          saveAndContinueLabel="Salvar e continuar"
          (submitted)="actions.push('submit')"
          (saveAndContinue)="actions.push('continue')"
          (cancelled)="actions.push('cancel')"
        />
      `
    })
    class FormUiHostComponent {
      errMsg = '';
      errList: string[] = [];
      actions: string[] = [];
    }

    TestBed.configureTestingModule({
      imports: [FormUiHostComponent]
    });
    const fixture = TestBed.createComponent(FormUiHostComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')).toBeNull();
    expect(el.querySelector('.section-step')?.textContent?.trim()).toBe('1');
    expect(el.querySelector('.field-slot')?.textContent).toBe('Campo');

    fixture.componentInstance.errMsg = 'Dados inválidos';
    fixture.componentInstance.errList = ['cpfCnpj: CPF inválido'];
    fixture.detectChanges();

    const alertEl = el.querySelector('[role="alert"]');
    expect(alertEl).not.toBeNull();
    expect(alertEl?.textContent).toContain('cpfCnpj: CPF inválido');
    expect(alertEl?.textContent).toContain('tr-99');

    const buttons = Array.from(el.querySelectorAll<HTMLButtonElement>('apex-form-actions ion-button'));
    buttons.forEach((btn) => btn.click());
    expect(fixture.componentInstance.actions).toEqual(['cancel', 'continue', 'submit']);
  });

  it('renders ApexForecastRangeChartComponent cone, lines, sr-only table and handles empty state', () => {
    @Component({
      standalone: true,
      imports: [ApexForecastRangeChartComponent],
      template: `<apex-forecast-range-chart [points]="pts" ariaTitle="Gráfico Forecast Cone"></apex-forecast-range-chart>`
    })
    class ForecastChartHostComponent {
      pts: ApexForecastRangePoint[] = [];
    }

    TestBed.configureTestingModule({
      imports: [ForecastChartHostComponent]
    });
    const fixture = TestBed.createComponent(ForecastChartHostComponent);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Sem pontos numéricos');

    fixture.componentInstance.pts = [
      { label: 'nov/26', realista: 10000, otimista: 11000, pessimista: 8500, orcado: 9800, realizado: 10200 },
      { label: 'dez/26', realista: 12000, otimista: 13200, pessimista: 10200, orcado: 11500, realizado: null }
    ];
    fixture.detectChanges();

    expect(el.querySelector('svg.fc-svg')).not.toBeNull();
    expect(el.querySelectorAll('table.apex-sr-only tbody tr').length).toBe(2);
    const ptBtn = el.querySelector<SVGGElement>('.pt-group');
    expect(ptBtn).not.toBeNull();
    ptBtn?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    fixture.detectChanges();
    expect(el.querySelector('.leg-active')?.textContent).toContain('nov/26');
  });
});
