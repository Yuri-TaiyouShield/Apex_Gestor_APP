import { expect, Page, test } from '@playwright/test';

const API = process.env.APEX_E2E_API_URL || 'http://127.0.0.1:8080';
const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

async function loginAs(page: Page, username: string): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill(username);
  await fields.nth(1).fill(PASSWORD);
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
}

test.describe('Isolamento Multi-Filial e Header X-Filial-Id', () => {
  test('troca de filial ativa atualiza contexto de estoque/caixa e envia X-Filial-Id sem vazamento cross-filial', async ({ page }) => {
    await loginAs(page, 'v5_dono');

    const observedFilialHeaders: string[] = [];
    page.on('request', (req) => {
      if (req.url().includes('/api/')) {
        const header = req.headers()['x-filial-id'];
        if (header) {
          observedFilialHeaders.push(header);
        }
      }
    });

    await page.goto('/products');
    await expect(page.locator('h1:visible')).toContainText('Produtos');

    const token = await page.evaluate(() => sessionStorage.getItem('apex.accessToken') || '');
    expect(token.length).toBeGreaterThan(10);

    const filiaisRes = await page.request.get(`${API}/api/filiais`, {
      headers: { Authorization: `Bearer ${token}` }
    });
    expect(filiaisRes.ok()).toBeTruthy();
    const filiais: Array<{ idFilial: number; nome: string; ativo?: boolean }> = await filiaisRes.json();
    const ativas = filiais.filter((f) => f.ativo !== false);

    if (ativas.length >= 2) {
      const targetBranch = ativas[1];
      await page.evaluate((id) => {
        localStorage.setItem('apex.activeFilialId', String(id));
        window.dispatchEvent(new CustomEvent('apex-filial-changed', { detail: { filialId: id } }));
      }, targetBranch.idFilial);

      await page.goto('/invoice-entry');
      await expect(page.locator('.branch-pill')).toContainText(targetBranch.nome);
      expect(observedFilialHeaders).toContain(String(targetBranch.idFilial));
    }
  });

  test('ignora header X-Filial-Id forjado e bloqueia troca para filial não pertencente ao tenant com 403/404', async ({ page }) => {
    await loginAs(page, 'v5_vendedor');
    const token = await page.evaluate(() => sessionStorage.getItem('apex.accessToken') || '');

    // (a) Header X-Filial-Id: 999999 é ignorado pelo backend, que extrai filialId exclusivamente do JWT assinado
    const productsRes = await page.request.get(`${API}/api/produtos`, {
      headers: {
        Authorization: `Bearer ${token}`,
        'X-Filial-Id': '999999'
      }
    });
    expect(productsRes.ok()).toBeTruthy();
    const products: Array<{ filialId?: number }> = await productsRes.json();
    expect(products.every((p) => p.filialId !== 999999)).toBeTruthy();

    // (b) Troca explícita para filial inexistente/não autorizada via POST /api/auth/trocar-filial retorna 403 ou 404
    const switchRes = await page.request.post(`${API}/api/auth/trocar-filial`, {
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json'
      },
      data: { filialId: 999999 }
    });
    expect([403, 404]).toContain(switchRes.status());
  });
});
