import { expect, Page, test } from '@playwright/test';

const FINANCE_ROUTES = [
  '/finance',
  '/finance/foundation',
  '/finance/dre',
  '/finance/cash-flow',
  '/finance/indicators',
  '/finance/budget',
  '/finance/forecast',
  '/finance-operations'
];

const VIEWPORTS = [
  { name: 'Desktop', width: 1440, height: 900 },
  { name: 'Tablet', width: 768, height: 1024 },
  { name: 'Mobile', width: 390, height: 844 }
];

async function loginAsOwner(page: Page): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill('v5_dono');
  await fields.nth(1).fill('Apex@2026');
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
}

async function applyAndVerifyTheme(page: Page, theme: 'light' | 'dark'): Promise<string> {
  return page.evaluate((t) => {
    const root = document.documentElement;
    if (t === 'dark') {
      root.setAttribute('data-theme', 'dark-executive');
      root.classList.add('ion-palette-dark');
    } else {
      root.setAttribute('data-theme', 'premium-light');
      root.classList.remove('ion-palette-dark');
    }
    return getComputedStyle(root).getPropertyValue('--apex-bg-canvas').trim();
  }, theme);
}

test.describe('Modulo Financeiro — UX/UI, Scroll, Responsividade e Temas', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`Valida scroll ion-content, zero overflow, teclado e tema ${theme} nas 8 rotas x 3 viewports`, async ({ browser }) => {
      test.setTimeout(180_000);
      const observedCanvasBg = new Set<string>();

      for (const vp of VIEWPORTS) {
        const context = await browser.newContext({ viewport: { width: vp.width, height: vp.height } });
        const page = await context.newPage();
        const pageErrors: string[] = [];
        const consoleErrors: string[] = [];
        const serverErrors: string[] = [];

        page.on('pageerror', (err) => pageErrors.push(err.message));
        page.on('console', (msg) => {
          if (msg.type() === 'error') {
            consoleErrors.push(msg.text());
          }
        });
        page.on('response', (res) => {
          if (res.status() >= 500) {
            serverErrors.push(`${res.status()} ${res.url()}`);
          }
        });

        await loginAsOwner(page);

        for (const route of FINANCE_ROUTES) {
          await page.goto(route);
          await expect(page).toHaveURL(new RegExp(route.replace(/\//g, '\\/') + '$'));

          const canvasBg = await applyAndVerifyTheme(page, theme);
          expect(canvasBg, `Token --apex-bg-canvas vazio em ${route} (${theme})`).not.toBe('');
          observedCanvasBg.add(canvasBg);

          const activePage = page.locator('ion-router-outlet > .ion-page:not(.ion-page-hidden)').first();
          const ionContent = activePage.locator('ion-content').first();
          await expect(ionContent, `ion-content ausente em ${route} (${vp.name}/${theme})`).toBeVisible({ timeout: 15_000 });
          await expect(activePage.locator('h1').first()).toBeVisible({ timeout: 15_000 });

          await page.waitForTimeout(200);

          const metrics = await ionContent.evaluate(async (el: any) => {
            const scrollEl = typeof el.getScrollElement === 'function' ? await el.getScrollElement() : el;
            const sh = scrollEl.scrollHeight;
            const ch = scrollEl.clientHeight;
            if (sh > ch + 20) {
              scrollEl.scrollTop = 200;
            }
            return {
              scrollHeight: sh,
              clientHeight: ch,
              afterTop: scrollEl.scrollTop,
              docScrollWidth: document.documentElement.scrollWidth,
              innerWidth: window.innerWidth
            };
          });

          expect(metrics.clientHeight, `clientHeight=0 em ${route} (${vp.name})`).toBeGreaterThan(0);
          if (metrics.scrollHeight > metrics.clientHeight + 20) {
            expect(metrics.afterTop, `Scroll vertical bloqueado em ${route} (${vp.name}/${theme})`).toBeGreaterThan(0);
          }
          expect(
            metrics.docScrollWidth,
            `Overflow horizontal em ${route} (${vp.name}/${theme}): ${metrics.docScrollWidth} > ${metrics.innerWidth}`
          ).toBeLessThanOrEqual(metrics.innerWidth + 2);

          if (vp.name === 'Desktop' && route === '/finance/dre') {
            let focusedTag = 'BODY';
            for (let i = 0; i < 6; i++) {
              await page.keyboard.press('Tab');
              focusedTag = await page.evaluate(() => document.activeElement?.tagName || 'BODY');
              if (focusedTag !== 'BODY') break;
            }
            expect(focusedTag, `Foco de teclado nao saiu de BODY em /finance/dre (${theme})`).not.toBe('BODY');
          }
        }

        expect(pageErrors, `pageErrors em ${vp.name}/${theme}`).toEqual([]);
        expect(serverErrors, `HTTP 5xx em ${vp.name}/${theme}`).toEqual([]);
        expect(consoleErrors, `consoleErrors em ${vp.name}/${theme}`).toEqual([]);
        await context.close();
      }

      if (theme === 'dark') {
        expect(observedCanvasBg.size).toBeGreaterThanOrEqual(1);
        for (const bg of observedCanvasBg) {
          expect(bg.toLowerCase()).not.toBe('#f8fafc');
          expect(bg.toLowerCase()).not.toBe('#ffffff');
        }
      }
    });
  }
});
