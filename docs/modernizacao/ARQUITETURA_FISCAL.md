# Arquitetura Fiscal Brasileira — Apex Gestor (`com.apexgestor.fiscal`)

## 1. Visao Geral & Honestidade Tecnica

O nucleo fiscal (`V26` + `com.apexgestor.fiscal.*`) implementa o ciclo completo de preparacao, tributacao, assinatura, contingencia e obrigacoes acessorias para **NF-e 55** e **NFC-e 65** (layout 4.00), mantendo separacao estrita entre:
- **Capacidades locais/homologadas no codigo:** geracao de chave Mod-11, calculo tributario, builder XML 4.00, assinatura XMLDSig (`javax.xml.crypto.dsig`), QRCode v2.00 (CSC) e NT 2025.001 v3.00, cofre A1 AES-256-GCM, DANFE PDF (OpenPDF 3.0.7 A4 e 80mm/58mm) + ESC/POS, SPED/Sintegra/IBPT/Portal do Contador.
- **Dependencias externas para emissao legal em producao:** certificado digital ICP-Brasil **A1** (`.pfx`/`.p12`) valido da empresa, chave mestra `APEX_FISCAL_MASTER_KEY`, credenciamento na SEFAZ da UF, CSC para QRCode v2.00 (ou credenciais de provedor REST). Em `prod` (`tpAmb=1`), `HomologacaoSimuladaAdapter` e bloqueado em modo fail-closed. Certificado **A3** permanece restrito a bridge local PKCS#11 em desktop.

## 2. Componentes Principais

- **Cofre A1 (`FiscalCryptoVaultService`, `CertificadoDigitalService`):** valida senha/chave/CNPJ contra `Filial`, cifra PFX e senha com AES-256-GCM e gera alertas de expiracao (`60/30/15/7/1` dias).
- **Motor Tributario (`TributacaoCalculator`):** CRT 1/2/3/4 (CSOSN / CST), ICMS/ST/FCP/IPI/PIS/COFINS, carga aproximada IBPT (Lei 12.741/2012) e calculo extensivel da Reforma Tributaria (CBS/IBS-UF/IBS-Mun/IS via `RegraTributariaFiscal` versionada por vigencia com `cClassTrib` e `cstIbsCbs`, sem inventar aliquotas futuras obrigatorias).
- **Adaptadores (`FiscalProviderPort`):** `SefazNativoSoapAdapter` (mTLS PKCS#12 TLS 1.2+ SOAP 1.2 para `NFeAutorizacao4`, `RetAutorizacao4`, `ConsultaProtocolo4`, `RecepcaoEvento4`, `Inutilizacao4`, `StatusServico4`), `FocusNfeFiscalAdapter`, `NuvemFiscalAdapter`, `TecnospeedFiscalAdapter`, e `HomologacaoSimuladaAdapter` (`dev`/`test`/`local` apenas).
- **Contingencia Legal (`ContingenciaFiscalService`):** aplica regras por UF (ex.: bloqueia EPEC onde proibido, gerencia `OFFLINE_NFCE` `tpEmis=9` via `nota_fiscal_contingencia_outbox` com alerta de prazo legal de 24h e `SVC-AN`/`SVC-RS`/`FS-DA`).
- **Obrigacoes Acessorias (`ObrigacoesAcessoriasService`):** validador pre-exportacao, importador IBPT CSV, SPED EFD ICMS/IPI (Blocos 0, C, E, H, 9), EFD Contribuicoes (Blocos 0, C, M, 9), Sintegra (Registros 10, 11, 50, 54, 74 com estoque `DECIMAL`, 75, 90) e pacote mensal ZIP do Portal do Contador com `MANIFEST_SHA256.txt`.
