# Impressão e Documentos Comerciais/Fiscais — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Escopo:** Pipeline unificado de impressão Web/Desktop, geradores OpenPDF no backend e impressão térmica ESC/POS (`FE-06`, `FE-07`, `DANFE-QR`).

---

## 1. Arquitetura Unificada no Frontend (`FE-06`)

Consolidada na Onda 2 (`f6f0eabe`) e coberta por testes unitários na Onda 3 (`3f6789fd`):

- **Serviço Central (`CommercialDocumentPrintService`):** Substituiu os 3 builders duplicados antes espalhados em `point-of-sale.page.ts`, `cashier.page.ts` e `sales-history.page.ts`.
- **Modal de Preview e Impressão Web (`ApexPrintPreviewModalComponent` + `@media print`):**
  - Renderização preguiçosa (lazy) em `styles.css` e no modal para formatos **`A4`**, **`80mm`** e **`58mm`** (cupom térmico na Web via `window.print()`, eliminando o impasse anterior em que `F10` sem Web Serial caía apenas em log recolhido).
  - Suporte explícito a metadados completos: empresa/filial, CNPJ/endereço, cliente + CPF/CNPJ/telefone, data/hora de emissão, número do documento, vendedor, quantidade fracionada + unidade (`UN`, `KG`, `M2`, `M3`), desconto por item e geral, observações, validade (no orçamento) e marcação de **2ª Via** (`segundaVia=true`).
  - Aviso obrigatório **`"DOCUMENTO COMERCIAL SEM VALOR FISCAL"`** em documentos não fiscais, distinto de DANFE/DANFE NFC-e.
  - Ações integradas no modal: `window.print()`, download de PDF gerado pelo backend (OpenPDF) e envio ESC/POS quando há impressora conectada.
- **Bridge Desktop (`Apex_Gestor/electron/hardware-bridge.cjs` e `core/hardware/esc-pos.encoder.ts`):** Atualizados com quantidade fracionada, unidade, metadados comerciais completos e comando nativo de QR Code **`GS ( k`** (`1d286b`).

---

## 2. Geradores PDF e Térmicos no Backend (`FE-07`)

Implementados em `25614ed2` (`Apex-Gestordemo`) com testes de regressão:

1. **`OrcamentoPdfGenerator`:** Cabeçalho completo da Empresa/Filial (Razão Social, CNPJ, endereço), dados do cliente (nome, CPF/CNPJ, telefone), data/hora de emissão, validade, vendedor, tabela com `setHeaderRows(1)` para quebras multipágina limpas, formatação numérica/monetária `pt-BR`, quantidade fracionada + unidade, destaque `"DOCUMENTO COMERCIAL SEM VALOR FISCAL"` e selo `"2ª VIA"` quando `segundaVia=true`.
2. **`CarnePdfGenerator`:** Referência da venda + Empresa/Filial, formatação `pt-BR` e `setKeepTogether(true)` por parcela (evitando quebra de bloco no meio da página).
3. **`CommercialReceiptPdfGenerator` & `CommercialDocumentsController`:** Novo endpoint `GET /api{/v1}/vendas/{id}/comprovante.pdf?formato=A4|80MM|58MM&segundaVia=false` atendendo Web/Desktop com o documento oficial formatado pelo servidor.
4. **`DanfeRenderer` (NFC-e / NF-e):**
   - PDF NFC-e corrigido para altura dinâmica (eliminado corte fixo em `680f`), formatação `pt-BR`, exibição de formas de pagamento, troco e descontos.
   - ESC/POS corrigido com codepage **`CP850` / `IBM850`** para acentuação portuguesa e comando nativo **`GS ( k`** para QR Code térmico real.

---

## 3. Ressalva Aberta Documentada (`DANFE-QR` em PDF)

- **Achado da Revisão Independente (`#130`):** Em `DanfeRenderer.java:446-509`, o método `desenharMatrizQrVisual` renderiza no **PDF** uma matriz visual derivada de bits SHA-256 com 3 quadrados de alinhamento — ou seja, **não é um QR Code ISO/IEC 18004 escaneável** por leitores fiscais/celulares (diferente da saída ESC/POS `GS ( k` na linha `569`, que envia payload real para a impressora térmica).
- **Ação Obrigatória Pré-Emissão NFC-e em Produção:** Substituir `desenharMatrizQrVisual` por geração matricial real via biblioteca **`com.google.zxing:core`** antes de emitir NFC-e em ambiente de homologação/produção SEFAZ.
