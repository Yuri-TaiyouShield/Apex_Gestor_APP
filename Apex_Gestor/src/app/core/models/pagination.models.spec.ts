import { isPageResponse, normalizePageResponse } from './pagination.models';

describe('pagination.models', () => {
  it('normaliza arrays legados em PageResponse<T>', () => {
    const page = normalizePageResponse([{ id: 1 }, { id: 2 }, { id: 3 }], 0, 2);

    expect(page.content.length).toBe(3);
    expect(page.totalElements).toBe(3);
    expect(page.totalPages).toBe(2);
    expect(page.first).toBeTrue();
    expect(page.empty).toBeFalse();
  });

  it('preserva PageResponse<T> retornado pelo backend Spring Data', () => {
    const backendPage = {
      content: [{ id: 10 }],
      totalElements: 25,
      totalPages: 3,
      number: 1,
      size: 10
    };

    expect(isPageResponse(backendPage)).toBeTrue();
    const normalized = normalizePageResponse(backendPage);
    expect(normalized.totalElements).toBe(25);
    expect(normalized.first).toBeFalse();
    expect(normalized.last).toBeFalse();
    expect(normalized.empty).toBeFalse();
  });
});
