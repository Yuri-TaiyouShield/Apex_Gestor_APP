# Arquitetura PDV Offline-First, Atalhos e Hardware

## 1. Matriz de Capacidade Offline

| Classificacao (`PdvOfflineCapability`) | Operacoes | Comportamento |
|---|---|---|
| `OFFLINE_CAPABLE` | Rascunho de venda, leitura de catalogo cacheado, `PDV_PRE_VENDA`, `CAIXA_RECEBIMENTO_DINHEIRO` | Persistido localmente e enfileirado na outbox com `UUID Idempotency-Key` |
| `CONTINGENCY_CONDITIONAL` | `CONTINGENCIA_NFCE` (`tpEmis=9`) | Permitido offline **somente** quando `nfceContingenciaConfigurada == true` (A1 + CSC validos na UF) |
| `ONLINE_ONLY` | `NFE_55_STANDARD`, autorizacao TEF online, webhook PIX, consulta bureau de credito | Bloqueado offline e rejeitado no sync com codigo de conflito controlado |

## 2. Persistencia Local & Sync Idempotente

- **Frontend (`core/offline/`):** `LocalStoreService` seleciona automaticamente `window.apexDesktop.localDb` (`node:sqlite` WAL no Electron), IndexedDB (`ApexOfflineDB`) no Web/Capacitor, ou fallback em memoria em testes, sempre isolado por `(empresaId, filialId)`.
- **`PdvDraftStateService` & `CatalogCacheService`:** preservam itens (quantidades fracionadas `DECIMAL(15,4)`), descontos, cliente e pagamentos divididos entre reloads e quedas de rede.
- **`SyncOutboxService` + `PdvSyncController` (`/api/v1/pdv/sync/**`):** fila FIFO com backoff exponencial, estados `PENDING | SYNCING | SYNCED | CONFLICT | FAILED`, `UNIQUE (empresa_id, idempotency_key)` na tabela `pdv_sync_operacao` (`V28`), retornando recibos `SYNCED | DUPLICATE_ALREADY_PROCESSED | CONFLICT` e resolucao explicita do operador (`RETRY | DISCARD | ACK_MANUAL`) sem last-write-wins cego.

## 3. Atalhos Profissionais & Camada de Hardware

- **Atalhos (`PdvShortcutsService`):** `F1` (ajuda), `F2` (foco codigo de barras + sintaxe `qtd*codigo`, ex. `2.5*789...`), `F3` (cliente), `F4` (quantidade), `F6` (desconto), `F7` (pagamentos), `F8` (finalizar venda), `F9` (caixa/gaveta), `F10` (reimpressao), `Alt+Backspace` (cancelar), sem capturar `F5`/`F11`/`F12`/`Ctrl+*`.
- **Hardware (`core/hardware/`):** portas `ThermalPrinterPort` (`EscPosEncoder`), `CashDrawerPort`, `BarcodeScannerPort` (incluindo codigo de balanca EAN-13 `2CCCCCWWWWWD`), `ElectronicScalePort` (parsers Toledo Prix, Filizola e Urano) e `TefPinpadPort`, com adaptadores `ElectronHardwareAdapter`, `WebSerialHardwareAdapter` e `SimulatedHardwareAdapter` (explicitamente rotulado como simulador).
