import { expect, Page, test } from '@playwright/test';

const API = process.env.APEX_E2E_API_URL || 'http://127.0.0.1:8080';
const PASSWORD = 'Apex@2026';
const BARCODE = '7890000001001';

async function login(page: Page, login: string): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill(login);
  await fields.nth(1).fill(PASSWORD);
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.locator('h1:visible')).toBeVisible();
}

async function token(page: Page): Promise<string> {
  return page.evaluate(() => sessionStorage.getItem('apex.accessToken') || '');
}

function menuLink(page: Page, name: string) {
  return page.locator('ion-menu ion-item').getByRole('link', { name, exact: true });
}

async function stock(page: Page): Promise<number> {
  const response = await page.request.get(`${API}/api/produtos`, {
    headers: { Authorization: `Bearer ${await token(page)}` }
  });
  expect(response.ok()).toBeTruthy();
  const products = await response.json();
  return products.find((item: { codigoBarras?: string }) => item.codigoBarras === BARCODE).quantidadeEstoque;
}

test.describe.serial('homologação operacional v1', () => {
  test('Vendedor → Caixa, pagamento misto, estoque, histórico, RBAC e LGPD transversal', async ({ page }) => {
    await login(page, 'v5_vendedor');
    await expect(page.getByText('Privacidade ativa')).toBeVisible();
    await expect(page.getByText('Privacidade LGPD', { exact: true })).toHaveCount(0);
    await expect(page.locator('h1:visible')).toContainText('Dashboard do Vendedor');
    await expect(page.getByText('Meta do mes')).toBeVisible();
    await expect(menuLink(page, 'Caixa')).toHaveCount(0);
    await expect(menuLink(page, 'Financeiro')).toHaveCount(0);

    const navigationCount = await page.evaluate(() => performance.getEntriesByType('navigation').length);
    const stockBefore = await stock(page);
    await page.locator('ion-router-outlet').getByRole('link', { name: 'Abrir PDV', exact: true }).click();
    await expect(page).toHaveURL(/\/pos$/);
    expect(await page.evaluate(() => performance.getEntriesByType('navigation').length)).toBe(navigationCount);

    await page.locator('ion-searchbar input').fill(BARCODE);
    const productRow = page.locator('.product-row', { hasText: 'Cimento HML 50kg' }).first();
    await expect(productRow).toBeVisible();
    await productRow.getByRole('button', { name: 'Adicionar', exact: true }).click();
    await expect(page.locator('.cart-item-card')).toHaveCount(1);
    await page.locator('.cart-item-card').getByRole('button', { name: '+', exact: true }).click();
    await expect(page.locator('.cart-item-card .qty-input')).toHaveValue('2');
    await expect(page.locator('.summary-total')).toContainText('R$');

    let checkoutStatus = 0;
    let checkoutBody = '';
    const checkoutResponsePromise = new Promise<void>((resolve) => {
      page.route('**/api/vendas', async (route) => {
        if (route.request().method() === 'POST') {
          const response = await route.fetch();
          checkoutStatus = response.status();
          checkoutBody = await response.text();
          await route.fulfill({ response });
          resolve();
          return;
        }
        await route.continue();
      });
    });
    try {
      await page.getByRole('button', { name: /Enviar para o Caixa/ }).click();
      await checkoutResponsePromise;
    } finally {
      await page.unroute('**/api/vendas');
    }
    expect(checkoutStatus).toBeGreaterThanOrEqual(200);
    expect(checkoutStatus).toBeLessThan(300);
    const createdSale = JSON.parse(checkoutBody);
    const saleId = Number(createdSale.idVenda);
    const createdSaleNumber = String(createdSale.numeroVenda || `#${saleId}`);
    expect(saleId).toBeGreaterThan(0);
    await expect(page.locator('.pdv-page')).toContainText('enviada para pagamento no Caixa');

    await page.goto('/cashier');
    await expect(page).toHaveURL(/\/login\?redirect=%2Fcashier&reason=forbidden/);

    // Garante operacao da filial e sessao de caixa abertas para v5_caixa via gerente (hierarquia real)
    await login(page, 'v5_gerente');
    await menuLink(page, 'Caixa').click();
    await expect(page).toHaveURL(/\/cashier$/);
    const cashierPage = page.locator('.cashier-page:visible');
    await expect(cashierPage.getByRole('button', { name: 'Atualizar' })).toBeEnabled();
    const openOpBtn = cashierPage.getByRole('button', { name: 'Abrir Operação da Filial' });
    if (await openOpBtn.isVisible().catch(() => false)) {
      await openOpBtn.click();
      await expect(cashierPage.getByText(/Operação da filial #\d+ aberta/)).toBeVisible();
    }
    const openSessionsRes = await page.request.get(`${API}/api/caixa/sessoes-abertas`, {
      headers: { Authorization: `Bearer ${await token(page)}` }
    });
    expect(openSessionsRes.ok()).toBeTruthy();
    const openSessions: Array<{ operadorLogin?: string; status?: string }> = await openSessionsRes.json();
    const hasCaixaSession = openSessions.some((s) => s.operadorLogin === 'v5_caixa' && s.status === 'ABERTO');
    if (!hasCaixaSession) {
      const opLoginInput = cashierPage.locator('ion-input[label="Login do operador"] input');
      await opLoginInput.fill('v5_caixa');
      await cashierPage.getByRole('button', { name: 'Abrir sessão individual' }).click();
      await expect(cashierPage.getByText(/Sessão #\d+ aberta para v5_caixa/)).toBeVisible();
    }

    await login(page, 'v5_caixa');
    await expect(menuLink(page, 'Financeiro')).toHaveCount(0);
    await menuLink(page, 'Produtos / Estoque').click();
    await expect(page).toHaveURL(/\/products$/);
    await expect(page.getByRole('button', { name: /Novo/ })).toBeDisabled();
    await login(page, 'v5_caixa');
    await menuLink(page, 'Caixa').click();
    await expect(page).toHaveURL(/\/cashier$/);

    const pendingRow = page.locator('.pending-row', { hasText: createdSaleNumber }).first();
    await expect(pendingRow).toBeVisible();
    await pendingRow.getByRole('button', { name: 'Receber', exact: true }).click();

    const paymentCards = page.locator('.payment-line-card');
    await expect(paymentCards).toHaveCount(1);
    const firstAmountInput = paymentCards.nth(0).locator('ion-input[label="Valor (R$)"] input');
    await firstAmountInput.fill('20');
    await firstAmountInput.blur();

    await page.getByRole('button', { name: /Adicionar forma/ }).click();
    await expect(paymentCards).toHaveCount(2);

    const secondMethodSelect = paymentCards.nth(1).locator('ion-select[label="Forma"]');
    await secondMethodSelect.click();
    const selectAlert = page.locator('ion-alert');
    await expect(selectAlert).toBeVisible();
    await selectAlert.getByRole('radio', { name: 'PIX', exact: true }).click();
    await selectAlert.getByRole('button', { name: 'OK' }).click();
    await expect(selectAlert).toBeHidden();

    const faltaPagar = page.locator('.split-summary > div', { hasText: 'Falta pagar' });
    await expect(faltaPagar).toContainText('R$ 0,00');
    await page.getByRole('button', { name: /Confirmar recebimento/ }).click();
    await expect(page.locator('.cashier-page:visible').getByText(/Venda .* processada/)).toBeVisible();

    expect(await stock(page)).toBe(stockBefore - 2);

    await login(page, 'v5_vendedor');
    await menuLink(page, 'Histórico de Vendas').click();
    await page.locator('ion-searchbar input').fill(String(saleId));
    await page.getByRole('button', { name: 'Buscar' }).click();
    const historyId = page.locator('.history-page').getByRole('cell', { name: new RegExp(`^#${saleId}\\b`) });
    await expect(historyId).toBeVisible();
    const historyRow = historyId.locator('..');
    await expect(historyRow).toContainText('FINALIZADA');
    const saleNumber = (await historyRow.innerText()).match(/V-\d+-\d+/)?.[0];
    if (!saleNumber) {
      throw new Error(`Número operacional da venda #${saleId} não foi renderizado no histórico.`);
    }

    await login(page, 'v5_gerente');
    await menuLink(page, 'Histórico de Vendas').click();
    await page.locator('ion-searchbar input').fill(String(saleId));
    await page.getByRole('button', { name: 'Buscar' }).click();
    await page.getByRole('button', { name: 'Detalhes' }).first().click();
    // Solicita devolucao parcial pelo modal acessivel DialogService e cancela sem informar motivo
    await page.getByRole('button', { name: /Devolução parcial/ }).click();
    await page.locator('[role="dialog"]').getByRole('button', { name: 'Cancelar' }).click();
    await expect(page.getByText('Motivo obrigatório.').first()).toBeVisible();
    await menuLink(page, 'Financeiro').click();
    await expect(page.locator('h1:visible')).toContainText('Contas e conciliação');
    await expect(page.locator('.finance-page tbody tr').filter({ hasText: saleNumber })).toHaveCount(2);

    await login(page, 'v5_dono');
    await expect(menuLink(page, 'Financeiro')).toBeVisible();
    await menuLink(page, 'Financeiro').click();
    await expect(page.locator('h1:visible')).toContainText('Contas e conciliação');

    await login(page, 'v5_sysadmin');
    await expect(menuLink(page, 'Administração')).toBeVisible();
    await menuLink(page, 'Administração').click();
    await expect(page).toHaveURL(/\/admin-settings$/);
    await expect(page.getByText('Privacidade ativa')).toBeVisible();
    await expect(page.getByText('Privacidade LGPD', { exact: true })).toHaveCount(0);
  });

  test('inatividade apenas encerra a sessão e mantém o usuário no frontend', async ({ page }) => {
    await login(page, 'v5_vendedor');
    const frontendOrigin = new URL(page.url()).origin;

    await page.evaluate(() => {
      localStorage.setItem('apex.session.timeoutMinutes', '0.03');
      window.dispatchEvent(new Event('mousemove'));
    });

    await expect(page).toHaveURL(/\/login\?reason=inactivity/);
    await expect(page.getByText('Sessão encerrada por inatividade. Faça login novamente.')).toBeVisible();
    await expect(page.locator('h1:visible')).not.toContainText('Dashboard do Vendedor');
    expect(new URL(page.url()).origin).toBe(frontendOrigin);
    expect(page.url()).not.toContain('127.0.0.1:8080');
    expect(await page.evaluate(() => ({
      accessToken: sessionStorage.getItem('apex.accessToken'),
      authUser: localStorage.getItem('apex.authUser'),
      roles: localStorage.getItem('apex.roles'),
      empresa: localStorage.getItem('apex.activeEmpresaId'),
      filial: localStorage.getItem('apex.activeFilialId')
    }))).toEqual({ accessToken: null, authUser: null, roles: null, empresa: null, filial: null });
  });

  test('Toggle Sidebar recolhe e expande no desktop com persistência e fecha por Escape no celular', async ({ page }) => {
    await page.setViewportSize({ width: 1366, height: 900 });
    await login(page, 'v5_dono');

    const toggleBtn = page.locator('.sidebar-toggle-btn');
    const shellPane = page.locator('ion-split-pane.apex-shell-pane');
    await expect(toggleBtn).toBeVisible();
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    await toggleBtn.click();
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    await expect(shellPane).toHaveClass(/sidebar-collapsed/);

    await page.reload();
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    await expect(shellPane).toHaveClass(/sidebar-collapsed/);

    // Restaura expandido por atalho Ctrl+B (Control+b)
    await page.keyboard.press('Control+b');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');

    // Modo celular (drawer sobreposto) com fechamento por Escape
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(shellPane).toHaveClass(/drawer-mode/);
    await expect(page.locator('ion-menu')).toBeHidden();
    await toggleBtn.click();
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'true');
    await expect(page.locator('ion-menu')).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(toggleBtn).toHaveAttribute('aria-expanded', 'false');
    await expect(page.locator('ion-menu')).toBeHidden();
  });

  test('Fluxo unificado de Clientes: listagem, criação, retorno com filtros, edição e desativação', async ({ page }) => {
    await page.setViewportSize({ width: 1366, height: 900 });
    await login(page, 'v5_dono');

    await page.locator('ion-menu').getByRole('link', { name: 'Clientes CRM', exact: true }).click();
    await expect(page).toHaveURL(/\/clients/);
    await expect(page.locator('h1:visible')).toContainText('Clientes');

    const suffix = String(Date.now()).slice(-6);
    const createdName = `Cliente E2E ${suffix}`;
    const updatedName = `Cliente Editado ${suffix}`;
    const cpf = buildValidCpf(Number(suffix));

    // Aplica filtro de busca e status ativos antes de navegar para /clients/new
    const searchInput = page.getByLabel('Pesquisar clientes por nome, CPF/CNPJ, telefone, e-mail ou cidade');
    await page.getByRole('button', { name: /^Ativos\b/ }).click();
    await searchInput.fill(suffix);
    await expect(page).toHaveURL(new RegExp(`q=${suffix}`));

    await page.getByRole('button', { name: 'Novo cliente' }).click();
    await expect(page).toHaveURL(/\/clients\/new$/);

    await page.locator('#cpfCnpj').fill(cpf);
    await page.locator('#nomeRazao').fill(createdName);
    await page.locator('#telefone').fill('61999990000');
    await page.locator('#cep-0').fill('70000-000');
    await page.getByRole('button', { name: 'Salvar cliente' }).click();

    await expect(page).toHaveURL(new RegExp(`/clients\\?.*q=${suffix}`));
    await expect(page).toHaveURL(/status=active/);
    await expect(page.locator('table')).toContainText(createdName);

    await page.getByRole('button', { name: `Editar ${createdName}` }).click();
    await expect(page).toHaveURL(/\/clients\/\d+\/edit$/);
    await page.locator('#nomeRazao').fill(updatedName);
    await page.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page).toHaveURL(new RegExp(`/clients\\?.*q=${suffix}`));
    await expect(page.locator('table')).toContainText(updatedName);

    await page.getByRole('button', { name: `Mais ações para ${updatedName}` }).click();
    await page.getByRole('menuitem', { name: 'Desativar' }).click();
    const dialog = page.getByRole('alertdialog');
    await expect(dialog).toBeVisible();
    await dialog.getByRole('button', { name: 'Desativar', exact: true }).click();

    await page.getByRole('button', { name: /^Inativos\b/ }).click();
    await expect(page.locator('table')).toContainText(updatedName);
  });
});

function buildValidCpf(seed: number): string {
  const digits = Array.from({ length: 9 }, (_, i) => ((seed + i * 3 + 7) % 9) + 1);
  if (new Set(digits).size === 1) {
    digits[8] = (digits[8] % 9) + 1;
  }
  const calcDigit = (base: number[]): number => {
    const sum = base.reduce((acc, n, idx) => acc + n * (base.length + 1 - idx), 0);
    const mod = (sum * 10) % 11;
    return mod === 10 ? 0 : mod;
  };
  const d1 = calcDigit(digits);
  const d2 = calcDigit([...digits, d1]);
  return [...digits, d1, d2].join('');
}
