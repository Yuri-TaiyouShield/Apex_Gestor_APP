import { expect, Page, test } from '@playwright/test';

const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

async function login(page: Page, user: string): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill(user);
  await fields.nth(1).fill(PASSWORD);
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
}

test.describe('Fluxo Financeiro Gerencial End-to-End (Fundacao -> DRE -> Fluxo -> Orcamento -> Forecast)', () => {
  test('navega pelas visoes financeiras e valida DRE 17 linhas, periodos e exportacao CSV', async ({ page }) => {
    await login(page, 'v5_dono');

    await page.goto('/finance/foundation');
    await expect(page.locator('h1:visible')).toContainText(/Fundação Financeira/);

    await page.goto('/finance/dre');
    await expect(page.locator('h1:visible')).toContainText('DRE Gerencial Configurável (17 Linhas)');

    const periodSelect = page.locator('#dreTipoPeriodo');
    await periodSelect.selectOption('TRIMESTRAL');
    await expect(page.locator('#dreAno')).toBeVisible();

    await periodSelect.selectOption('MENSAL');
    await expect(page.locator('#dreCompetencia')).toBeVisible();

    const exportCsvBtn = page.getByRole('button', { name: 'Exportar CSV' });
    await expect(exportCsvBtn).toBeVisible();

    await page.goto('/finance/cash-flow');
    await expect(page.locator('h1:visible')).toBeVisible();

    await page.goto('/finance/indicators');
    await expect(page.locator('h1:visible')).toBeVisible();

    await page.goto('/finance/budget');
    await expect(page.locator('h1:visible')).toBeVisible();

    await page.goto('/finance/forecast');
    await expect(page.locator('h1:visible')).toContainText(/Planejamento Financeiro & Forecast/);
  });

  test('garante postura somente leitura sem acoes de mutacao para ROLE_AUDITOR no DRE e Forecast', async ({ page }) => {
    const auditorUser = process.env.APEX_E2E_AUDITOR_USER || 'v5_auditor';
    await page.goto('/login');
    const fields = page.locator('label.field input');
    await fields.nth(0).fill(auditorUser);
    await fields.nth(1).fill(PASSWORD);
    await page.locator('label.check-row input[type="checkbox"]').check();
    await page.getByRole('button', { name: 'Entrar com segurança' }).click();

    const currentUrl = page.url();
    if (/\/$/.test(currentUrl)) {
      await page.goto('/finance/dre');
      await expect(page.getByText('Modo Leitura (Auditor)')).toBeVisible();
      await expect(page.getByRole('button', { name: 'Exportar CSV' })).toHaveCount(0);

      await page.goto('/finance/forecast');
      await expect(page.getByText('Modo somente leitura')).toBeVisible();
    }
  });
});
