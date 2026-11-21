import {
  CrudListDefaults,
  crudStateToQueryParams,
  loadCrudListState,
  parseCrudQueryParams,
  readCrudReturnQueryParams,
  saveCrudListState
} from './crud-list-state';

describe('crud-list-state', () => {
  const defaults: CrudListDefaults = {
    status: 'all',
    sortKey: 'descricao',
    sortDir: 'asc',
    pageSize: 20,
    extraKeys: ['categoryId']
  };

  beforeEach(() => {
    sessionStorage.clear();
  });

  it('salva, carrega e gera queryParams preservando filtros extras por modulo e usuario', () => {
    saveCrudListState(
      'products',
      {
        q: 'Teclado',
        status: 'active',
        extra: { categoryId: '5' },
        sortKey: 'valorVenda',
        sortDir: 'desc',
        page: 2,
        pageSize: 50
      },
      'ana'
    );

    const stored = loadCrudListState('products', 'ana');
    expect(stored?.q).toBe('Teclado');
    expect(stored?.extra?.['categoryId']).toBe('5');

    expect(readCrudReturnQueryParams('products', 'ana', defaults)).toEqual({
      q: 'Teclado',
      status: 'active',
      categoryId: '5',
      sort: 'valorVenda',
      dir: 'desc',
      page: '2',
      size: '50'
    });

    expect(readCrudReturnQueryParams('products', 'ana', defaults, { resetPage: true })['page']).toBeUndefined();
  });

  it('interpreta queryParams externos com sanitizacao segura', () => {
    const parsed = parseCrudQueryParams(
      { q: 'Nota', status: 'invalido', categoryId: ' 9 ', page: '-4', size: '8', dir: 'desc' },
      defaults
    );
    expect(parsed.status).toBe('all');
    expect(parsed.extra['categoryId']).toBe('9');
    expect(parsed.page).toBe(1);
    expect(parsed.pageSize).toBe(8);
    expect(crudStateToQueryParams(parsed, defaults)['dir']).toBe('desc');
  });
});
