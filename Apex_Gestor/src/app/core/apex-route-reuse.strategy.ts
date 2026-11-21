import { Injectable } from '@angular/core';
import { ActivatedRouteSnapshot, DetachedRouteHandle, RouteReuseStrategy } from '@angular/router';

@Injectable()
export class ApexRouteReuseStrategy implements RouteReuseStrategy {
  shouldDetach(_route: ActivatedRouteSnapshot): boolean {
    void _route;
    return false;
  }

  store(_route: ActivatedRouteSnapshot, _handle: DetachedRouteHandle | null): void {
    void _route;
    void _handle;
    // No-op: operational screens must load their current route context every time.
  }

  shouldAttach(_route: ActivatedRouteSnapshot): boolean {
    void _route;
    return false;
  }

  retrieve(_route: ActivatedRouteSnapshot): DetachedRouteHandle | null {
    void _route;
    return null;
  }

  shouldReuseRoute(future: ActivatedRouteSnapshot, current: ActivatedRouteSnapshot): boolean {
    if (future.routeConfig !== current.routeConfig) {
      return false;
    }
    const sameIdentity = future.data?.['entity'] === current.data?.['entity']
      && future.data?.['mode'] === current.data?.['mode']
      && shallowEqualRecord(future.params, current.params);

    if (!sameIdentity) {
      return false;
    }

    if (future.data?.['reuseOnQueryParams'] === true) {
      return true;
    }

    return shallowEqualRecord(future.queryParams, current.queryParams);
  }
}

function shallowEqualRecord(
  left: Record<string, unknown> | undefined,
  right: Record<string, unknown> | undefined
): boolean {
  if (left === right) {
    return true;
  }
  const a = left ?? {};
  const b = right ?? {};
  const keysA = Object.keys(a);
  const keysB = Object.keys(b);
  if (keysA.length !== keysB.length) {
    return false;
  }
  return keysA.every((key) => Object.prototype.hasOwnProperty.call(b, key) && Object.is(a[key], b[key]));
}
