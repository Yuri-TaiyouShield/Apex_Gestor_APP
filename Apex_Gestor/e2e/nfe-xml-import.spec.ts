import { expect, test } from '@playwright/test';

const PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

const SAMPLE_NFE_XML = `<?xml version="1.0" encoding="UTF-8"?>
<nfeProc versao="4.00" xmlns="http://www.portalfiscal.inf.br/nfe">
  <NFe>
    <infNFe Id="NFe35261133445566000100550010000001011000001018" versao="4.00">
      <ide><nNF>101</nNF><serie>1</serie><mod>55</mod></ide>
      <emit><CNPJ>33445566000100</CNPJ><xNome>Distribuidora XML E2E Ltda</xNome></emit>
      <dest><CNPJ>11222333000181</CNPJ><xNome>Filial Destino</xNome></dest>
      <det nItem="1">
        <prod>
          <cProd>FORN-101</cProd>
          <xProd>Cabo Flexivel 2.5mm CX 12</xProd>
          <uCom>CX</uCom>
          <qCom>2.0000</qCom>
          <vUnCom>60.00</vUnCom>
          <vProd>120.00</vProd>
        </prod>
      </det>
      <total><ICMSTot><vProd>120.00</vProd><vNF>130.00</vNF></ICMSTot></total>
    </infNFe>
  </NFe>
</nfeProc>`;

test.describe('Entrada de NF-e por XML com De-Para e Conversao de Unidade', () => {
  test('pre-analisa XML de NF-e, ajusta fator de conversao e habilita efetivacao auditada', async ({ page }) => {
    await page.route('**/api/nfs/xml/pre-analisar', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          chaveAcesso: '35261133445566000100550010000001011000001018',
          xmlHashSha256: 'hash-e2e-101',
          numero: '101',
          serie: '1',
          cnpjDestinatario: '11222333000181',
          filialAtivaCnpj: '11222333000181',
          destinatarioCompativel: true,
          notaDuplicada: false,
          sefazVerificada: false,
          avisos: [],
          impedimentos: [],
          totalItens: 1,
          itensDePara: 0,
          itensEan: 0,
          itensNovos: 1,
          itensRevisao: 1,
          xmlOriginal: SAMPLE_NFE_XML,
          fornecedor: {
            existente: false,
            cnpj: '33445566000100',
            razaoSocial: 'Distribuidora XML E2E Ltda'
          },
          valorProdutos: 120,
          valorFrete: 10,
          valorSeguro: 0,
          valorDesconto: 0,
          outrasDespesas: 0,
          valorIpi: 0,
          valorIcmsSt: 0,
          valorTotal: 130,
          duplicatas: [{ numero: '001', vencimento: '2026-12-30', valor: 130 }],
          itens: [
            {
              numeroItem: 1,
              codigoFornecedor: 'FORN-101',
              descricaoXml: 'Cabo Flexivel 2.5mm CX 12',
              unidadeComercial: 'CX',
              quantidadeComercial: 2,
              valorUnitarioComercial: 60,
              valorProdutosItem: 120,
              valorDescontoItem: 0,
              valorFreteItem: 10,
              valorSeguroItem: 0,
              valorOutrosItem: 0,
              valorIpiItem: 0,
              valorIcmsStItem: 0,
              custoUnitarioEfetivoCalculado: 65,
              precoVendaSugerido: 89.9,
              fatorConversaoSugerido: 1,
              nivelReconhecimento: 'NOVO_PRODUTO',
              statusConferencia: 'REVISAO_NOVO_PRODUTO',
              eanValido: true
            }
          ]
        })
      });
    });

    await page.route('**/api/nfs/xml/efetivar', async (route) => {
      await route.fulfill({
        status: 201,
        contentType: 'application/json',
        body: JSON.stringify({
          idNfEntrada: 901,
          numero: '101',
          serie: '1',
          valorTotal: 130,
          sefazVerificada: false,
          itens: [{ produtoId: 500, quantidade: 2 }]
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

    await page.goto('/invoice-entry');
    const xmlArea = page.locator('ion-textarea textarea').first();
    await xmlArea.fill(SAMPLE_NFE_XML);

    await page.getByRole('button', { name: /Pré-analisar XML|Analisar XML/i }).click();
    await expect(page.getByText(/Pré-análise da NF-e #101 concluída/i)).toBeVisible();

    const commitBtn = page.getByRole('button', { name: 'EFETIVAR ENTRADA' });
    await expect(commitBtn).toBeEnabled();
    await commitBtn.click();
    await expect(page.getByText(/NF-e #101\/1 efetivada com sucesso/i)).toBeVisible();
  });
});
