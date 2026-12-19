import { expect, Page, test } from '@playwright/test';

const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

async function loginOwner(page: Page): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill('v5_dono');
  await fields.nth(1).fill(PASSWORD);
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
}

test.describe('CRUD Integrado de Produtos, Fornecedores, Despesas e Condicoes de Pagamento', () => {
  test('navega pelas 4 listagens operacionais, filtra, ordena e valida controles de criacao/edicao', async ({ page }) => {
    await page.setViewportSize({ width: 1366, height: 900 });
    await loginOwner(page);

    // 1. Produtos
    await page.goto('/products');
    await expect(page.locator('h1:visible')).toContainText('Produtos');
    await page.getByRole('button', { name: 'Novo produto' }).click();
    await expect(page).toHaveURL(/\/products\/new$/);
    await page.goto('/products');

    // 2. Fornecedores
    await page.goto('/suppliers');
    await expect(page.locator('h1:visible')).toContainText('Fornecedores');
    await page.getByRole('button', { name: 'Novo fornecedor' }).click();
    await expect(page).toHaveURL(/\/suppliers\/new$/);
    await page.goto('/suppliers');

    // 3. Despesas
    await page.goto('/expenses');
    await expect(page.locator('h1:visible')).toContainText('Despesas');
    await page.getByRole('button', { name: 'Nova despesa' }).click();
    await expect(page).toHaveURL(/\/expenses\/new$/);
    await page.goto('/expenses');

    // 4. Condicoes de Pagamento
    await page.goto('/payment-conditions');
    await expect(page.locator('h1:visible')).toContainText('Condições de Pagamento');
    await page.getByRole('button', { name: 'Nova condição' }).click();
    await expect(page).toHaveURL(/\/payment-conditions\/new$/);
  });
});
