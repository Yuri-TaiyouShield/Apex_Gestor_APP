import { ActivatedRouteSnapshot, Route } from '@angular/router';

import { ApexRouteReuseStrategy } from './apex-route-reuse.strategy';

function makeSnapshot(options: {
  routeConfig: Route | null;
  data?: Record<string, unknown>;
  params?: Record<string, string>;
  queryParams?: Record<string, string>;
}): ActivatedRouteSnapshot {
  return {
    routeConfig: options.routeConfig,
    data: options.data ?? {},
    params: options.params ?? {},
    queryParams: options.queryParams ?? {}
  } as unknown as ActivatedRouteSnapshot;
}

describe('ApexRouteReuseStrategy', () => {
  const strategy = new ApexRouteReuseStrategy();
  const routeConfig: Route = { path: 'clients' };

  it('reaproveita instancia de rota quando params e queryParams tem os mesmos valores mesmo em objetos distintos', () => {
    const current = makeSnapshot({
      routeConfig,
      data: { entity: 'clients' },
      params: { id: '4' },
      queryParams: { page: '2' }
    });
    const future = makeSnapshot({
      routeConfig,
      data: { entity: 'clients' },
      params: { id: '4' },
      queryParams: { page: '2' }
    });

    expect(strategy.shouldReuseRoute(future, current)).toBeTrue();
  });

  it('nao reaproveita quando param :id muda', () => {
    const current = makeSnapshot({
      routeConfig: { path: 'clients/:id' },
      params: { id: '4' }
    });
    const future = makeSnapshot({
      routeConfig: { path: 'clients/:id' },
      params: { id: '5' }
    });

    expect(strategy.shouldReuseRoute(future, current)).toBeFalse();
  });

  it('reaproveita listagem quando reuseOnQueryParams esta habilitado e queryParams mudam', () => {
    const current = makeSnapshot({
      routeConfig,
      data: { entity: 'clients', reuseOnQueryParams: true },
      queryParams: { q: 'joao' }
    });
    const future = makeSnapshot({
      routeConfig,
      data: { entity: 'clients', reuseOnQueryParams: true },
      queryParams: { q: 'maria', status: 'all' }
    });

    expect(strategy.shouldReuseRoute(future, current)).toBeTrue();
  });
});
