import { expect, test } from '@playwright/test';

const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

test.describe('PDV Atalhos, Rascunho Persistente e Fila Offline', () => {
  test('adiciona item por codigo de barras, persiste rascunho apos reload e trata modo offline', async ({ context, page }) => {
    await page.goto('/login');
    const fields = page.locator('label.field input');
    await fields.nth(0).fill('v5_vendedor');
    await fields.nth(1).fill(PASSWORD);
    await page.locator('label.check-row input[type="checkbox"]').check();
    await page.getByRole('button', { name: 'Entrar com segurança' }).click();
    await expect(page).toHaveURL(/\/$/);

    await page.goto('/pos');
    await expect(page.locator('h1:visible')).toContainText('Frente de Loja · Pré-venda');

    const searchInput = page.locator('ion-searchbar input');
    await expect(searchInput).toBeVisible();
    await searchInput.fill('7890000001001');

    const addProductBtn = page.locator('.product-row', { hasText: '7890000001001' }).locator('ion-button').first();
    await expect(addProductBtn).toBeVisible();
    await addProductBtn.click();
    await expect(page.locator('.cart-item-card')).toHaveCount(1);

    await page.reload();
    await expect(page).toHaveURL(/\/pos$/);
    await expect(page.locator('.cart-item-card')).toHaveCount(1);

    // Simula perda de rede e valida resiliencia sem crash
    await context.setOffline(true);
    await page.evaluate(() => window.dispatchEvent(new Event('offline')));
    await expect(page.locator('.cart-item-card')).toHaveCount(1);

    await context.setOffline(false);
    await page.evaluate(() => window.dispatchEvent(new Event('online')));

    const clearBtn = page.getByRole('button', { name: 'Limpar rascunho (Alt+⌫)' });
    await expect(clearBtn).toBeVisible();
    await clearBtn.click();
    const confirmBtn = page.locator('[role="alertdialog"], [role="dialog"]').getByRole('button', { name: /Limpar|Confirmar/i });
    await expect(confirmBtn).toBeVisible();
    await confirmBtn.click();
    await expect(page.locator('.cart-item-card')).toHaveCount(0);
  });
});
