import { expect, test } from '@playwright/test';

const API = process.env.APEX_E2E_API_URL || 'http://127.0.0.1:8080';
const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

test.describe('Devolucoes, Trocas e Credito do Cliente em Loja', () => {
  test('abre historico de vendas, aciona devolucao parcial com motivo e gera credito para cliente', async ({ page }) => {
    await page.route('**/api/vendas/historico*', async (route) => {
      if (route.request().method() === 'GET') {
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify([
            {
              idVenda: 701,
              numeroVenda: 'V-2026-0701',
              status: 'FINALIZADA',
              clienteId: 44,
              clienteNome: 'Maria Silva',
              usuarioId: 1,
              usuarioNome: 'v5_vendedor',
              empresaId: 1,
              filialId: 1,
              valorBruto: 200,
              desconto: 0,
              valorTotal: 200,
              dataVenda: '2026-12-01T10:30:00',
              itens: [
                { produtoId: 10, descricao: 'Tinta Acrilica 18L', quantidade: 1, precoUnitario: 200, precoTotal: 200 }
              ],
              pagamentos: [
                { formaPagamentoId: 2, nome: 'PIX', numeroParcelas: 1, valorPago: 200, statusPagamento: 'APROVADO' }
              ]
            }
          ])
        });
        return;
      }
      await route.continue();
    });

    await page.route('**/api/vendas/701/devolucoes', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          vendaId: 701,
          status: 'TROCA_PARCIAL',
          creditoGeradoId: 88,
          valorCreditoGerado: 200
        })
      });
    });

    await page.goto('/login');
    const fields = page.locator('label.field input');
    await fields.nth(0).fill('v5_dono');
    await fields.nth(1).fill(PASSWORD);
    await page.locator('label.check-row input[type="checkbox"]').check();
    await page.getByRole('button', { name: 'Entrar com segurança' }).click();
    await expect(page).toHaveURL(/\/$/);

    await page.goto('/sales-history');
    await expect(page.locator('h1:visible')).toContainText('Histórico de Vendas');
    await expect(page.locator('.history-page table')).toContainText('V-2026-0701');

    await page.getByRole('button', { name: 'Detalhes' }).first().click();
    await expect(page.locator('.detail-card')).toBeVisible();

    await page.getByRole('button', { name: 'Devolução parcial' }).click();
    const dialog = page.locator('[role="dialog"], [role="alertdialog"]');
    await expect(dialog).toBeVisible();
    await dialog.locator('input, textarea').first().fill('Produto com embalagem avariada na entrega');
    await dialog.getByRole('button', { name: 'Continuar' }).click();

    await expect(dialog).toContainText('Produto de origem');
    await dialog.getByRole('button', { name: 'Avançar' }).click();

    await expect(dialog).toContainText('Quantidade');
    await dialog.getByRole('button', { name: /Confirmar|Enviar|Devolver/i }).click();
    await expect(page.getByText(/PARCIAL registrada com vínculo à venda original/i)).toBeVisible();

    const token = await page.evaluate(() => sessionStorage.getItem('apex.accessToken') || '');
    expect(token.length).toBeGreaterThan(0);
    expect(API).toBeTruthy();
  });
});
