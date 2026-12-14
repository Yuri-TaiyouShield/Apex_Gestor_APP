import { expect, Page, test } from '@playwright/test';

const TEST_PASSWORD = process.env.APEX_E2E_PASSWORD || 'Apex@2026';

// 1x1 transparent PNG bytes for evidence preview verification
const SAMPLE_PNG_BYTES = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=',
  'base64'
);

interface MockSessionOptions {
  login?: string;
  roles: string[];
  features?: string[];
  filialId?: number;
  filialNome?: string;
  filiais?: Array<{ idFilial: number; nome: string; cnpj?: string; ativo?: boolean }>;
  onVendaPost?: (payload: Record<string, unknown>) => void;
  onLogisticsRequest?: (url: string, headers: Record<string, string>) => void;
}

const LOGISTICS_ROUTE_EXPECTATIONS: ReadonlyArray<{ path: string; title: string }> = [
  { path: '/logistics/dashboard', title: 'Dashboard Operacional de Entregas' },
  { path: '/logistics/schedules', title: 'Agenda de Entregas e Disponibilidade' },
  { path: '/logistics/pending-orders', title: 'Pedidos Pendentes e Divisão de Entregas' },
  { path: '/logistics/picking', title: 'Controle de Separação (Picking)' },
  { path: '/logistics/conference', title: 'Conferência de Mercadorias' },
  { path: '/logistics/orders', title: 'Ordens de Entrega' },
  { path: '/logistics/loads', title: 'Cargas e Romaneios' },
  { path: '/logistics/dispatch', title: 'Carregamento e Expedição' },
  { path: '/logistics/tracking', title: 'Acompanhamento de Entregas' },
  { path: '/logistics/driver', title: 'Painel do Motorista' },
  { path: '/logistics/occurrences', title: 'Ocorrências e Conferência de Retornos' },
  { path: '/logistics/reports', title: 'Indicadores OTIF e Relatórios Logísticos' },
  { path: '/logistics/fleet', title: 'Frota, Motoristas e Ajudantes' },
  { path: '/logistics/routes', title: 'Regiões, Rotas e Endereçamento Físico' },
  { path: '/logistics/settings', title: 'Parâmetros Logísticos, Janelas e Calendário' }
];

const REPORT_CATALOG_ITEMS = [
  { tipo: 'ENTREGAS_PERIODO', titulo: 'Entregas por Período', descricao: 'Ordens de entrega no período' },
  { tipo: 'ENTREGAS_ATRASADAS', titulo: 'Entregas Atrasadas', descricao: 'Ordens em atraso por SLA' },
  { tipo: 'ENTREGAS_PARCIAIS', titulo: 'Entregas Parciais', descricao: 'Entregas com saldo remanescente' },
  { tipo: 'ENTREGAS_CANCELADAS', titulo: 'Entregas Canceladas', descricao: 'Cancelamentos auditados' },
  { tipo: 'ENTREGAS_POR_MOTORISTA', titulo: 'Entregas por Motorista', descricao: 'Produtividade por motorista' },
  { tipo: 'ENTREGAS_POR_VEICULO', titulo: 'Entregas por Veículo', descricao: 'Uso e ocupação de veículos' },
  { tipo: 'ENTREGAS_POR_REGIAO', titulo: 'Entregas por Região', descricao: 'Distribuição geográfica' },
  { tipo: 'ENTREGAS_POR_CLIENTE', titulo: 'Entregas por Cliente', descricao: 'Histórico por destinatário' },
  { tipo: 'PEDIDOS_SEM_AGENDAMENTO', titulo: 'Pedidos sem Agendamento', descricao: 'Backlog aguardando agenda' },
  { tipo: 'AGENDAMENTOS_CAPACIDADE', titulo: 'Agendamentos e Capacidade', descricao: 'Uso de janelas' },
  { tipo: 'SEPARACAO_PRODUTIVIDADE', titulo: 'Produtividade de Separação', descricao: 'Linhas e UPH por operador' },
  { tipo: 'DIVERGENCIAS_SEPARACAO', titulo: 'Divergências de Separação', descricao: 'Quebras e faltas no picking' },
  { tipo: 'CARGAS_ROMANEIOS', titulo: 'Cargas e Romaneios', descricao: 'Manifestos e despacho' },
  { tipo: 'OCORRENCIAS_POR_MOTIVO', titulo: 'Ocorrências por Motivo', descricao: 'Causas de insucesso' },
  { tipo: 'RETORNOS_DEVOLUCOES', titulo: 'Retornos e Devoluções', descricao: 'Triagem física pós-viagem' },
  { tipo: 'AVARIAS_PERDAS_TRANSPORTE', titulo: 'Avarias e Perdas', descricao: 'Itens avariados ou extraviados' },
  { tipo: 'COMPROVANTES_POD', titulo: 'Comprovantes (POD)', descricao: 'Assinaturas e fotos de entrega' },
  { tipo: 'CUSTO_FRETE_LOGISTICO', titulo: 'Custo de Frete Logístico', descricao: 'Custo médio por entrega' },
  { tipo: 'SLA_OTIF_PERIODO', titulo: 'SLA & OTIF por Período', descricao: 'Evolução On-Time In-Full' },
  { tipo: 'CUSTODIA_ESTOQUE_LOGISTICO', titulo: 'Custódia de Estoque', descricao: 'Reservas em expedição' }
];

function emptyPageResponse<T>(content: T[] = []) {
  return {
    content,
    number: 0,
    page: 0,
    size: 20,
    totalElements: content.length,
    totalPages: content.length > 0 ? 1 : 0,
    first: true,
    last: true
  };
}

async function installLogisticsApiMock(page: Page, options: MockSessionOptions): Promise<void> {
  let activeFilialId = options.filialId ?? 1;
  const filiais = options.filiais ?? [
    { idFilial: 1, nome: 'Filial 1 - Matriz', cnpj: '11222333000181', ativo: true },
    { idFilial: 2, nome: 'Filial 2 - Norte', cnpj: '11222333000262', ativo: true }
  ];
  let activeFilialNome = options.filialNome ?? filiais.find((f) => f.idFilial === activeFilialId)?.nome ?? 'Filial 1 - Matriz';
  const features = options.features ?? ['BASIC_PRICING', 'FINANCIAL_CORE', 'LOGISTICS_DELIVERY'];

  await page.route('**/actuator/health', async (route) => {
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ status: 'UP' })
    });
  });

  await page.route('**/api/**', async (route) => {
    const req = route.request();
    const url = new URL(req.url());
    const pathname = url.pathname;
    const method = req.method();
    const headers = req.headers();

    const json = async (body: unknown, status = 200) => {
      await route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(body)
      });
    };

    if (pathname === '/api/auth/login' && method === 'POST') {
      await json({
        accessToken: 'mock-jwt-access-token-e2e',
        refreshToken: 'mock-jwt-refresh-token-e2e',
        expiresIn: 3600,
        usuarioId: 101,
        login: options.login ?? 'v5_gerente',
        nome: 'Operador Logística E2E',
        roles: options.roles,
        empresaId: 1,
        filialId: activeFilialId,
        filialNome: activeFilialNome,
        filialCnpj: '11222333000181'
      });
      return;
    }

    if (pathname === '/api/auth/trocar-filial' && method === 'POST') {
      const payload = req.postDataJSON() as { filialId?: number } | null;
      const target = filiais.find((f) => f.idFilial === Number(payload?.filialId));
      if (!target) {
        await json({ message: 'Filial não autorizada para este usuário.' }, 403);
        return;
      }
      activeFilialId = target.idFilial;
      activeFilialNome = target.nome;
      await json({
        accessToken: `mock-jwt-filial-${target.idFilial}`,
        refreshToken: 'mock-jwt-refresh-token-e2e',
        expiresIn: 3600,
        usuarioId: 101,
        login: options.login ?? 'v5_gerente',
        nome: 'Operador Logística E2E',
        roles: options.roles,
        empresaId: 1,
        filialId: target.idFilial,
        filialNome: target.nome,
        filialCnpj: target.cnpj ?? '11222333000181'
      });
      return;
    }

    if (pathname === '/api/auth/logout') {
      await json({ ok: true });
      return;
    }

    if (pathname === '/api/licenses/entitlement') {
      await json({
        tenantCode: 'apex-e2e',
        tenantName: 'Apex Materiais E2E',
        subscriptionTier: 'Enterprise',
        status: 'ACTIVE',
        emGracePeriod: false,
        features
      });
      return;
    }

    if (pathname === '/api/filiais' || pathname === '/api/filiais/minhas') {
      await json(filiais);
      return;
    }

    if (pathname === '/api/produtos') {
      await json([
        {
          idProduto: 10,
          codigoBarras: '7890000001001',
          codigoInterno: 'CIM-50',
          descricao: 'Cimento CP-II 50kg',
          unidadeMedida: 'SC',
          valorVenda: 38.9,
          quantidadeEstoque: 120,
          status: 1,
          filialId: activeFilialId
        }
      ]);
      return;
    }

    if (pathname === '/api/clientes') {
      await json([
        {
          idCliente: 44,
          nomeRazao: 'Construtora Alfa Ltda',
          cpfCnpj: '12345678000199',
          status: 1,
          enderecos: [
            {
              idEndereco: 201,
              logradouro: 'Av. Comercial Sul',
              numero: '500',
              bairro: 'Taguatinga',
              cidade: 'Brasília',
              regiaoEntregaId: 30
            }
          ]
        }
      ]);
      return;
    }

    if (pathname === '/api/condicoes-pagamento') {
      await json([{ idCondicaoPagamento: 1, nome: 'À Vista', quantidadeParcelas: 1, ativo: true }]);
      return;
    }

    if (pathname === '/api/vendas' && method === 'POST') {
      const body = (req.postDataJSON() ?? {}) as Record<string, unknown>;
      options.onVendaPost?.(body);
      await json({
        idVenda: 880,
        numeroVenda: 'V-2026-0880',
        status: 'AGUARDANDO_CAIXA'
      }, 201);
      return;
    }

    if (pathname === '/api/dashboard' || pathname.startsWith('/api/dashboard/')) {
      await json({
        faturamentoDia: 0,
        vendasHoje: 0,
        ticketMedio: 0,
        alertasEstoque: 0,
        contasReceberHoje: 0,
        contasPagarHoje: 0
      });
      return;
    }

    if (pathname.startsWith('/api/logistica/')) {
      options.onLogisticsRequest?.(pathname, headers);
    }

    if (pathname === '/api/logistica/dashboard') {
      await json({
        dataInicio: '2026-11-15',
        dataFim: '2026-12-14',
        contadores: {
          hoje: 5,
          proximosDias: 12,
          atrasadas: 2,
          aguardandoSeparacao: 4,
          emSeparacao: 3,
          aguardandoConferencia: 2,
          aguardandoCarregamento: 6,
          prontasExpedicao: 3,
          emTransito: 7,
          concluidas: 28,
          parciais: 1,
          comOcorrencia: 2,
          canceladas: 1,
          pedidosSemAgendamento: 3,
          prioritarias: 4
        },
        series: {
          porDia: [
            { chave: '2026-12-13', label: '2026-12-13', valor: 14 },
            { chave: '2026-12-14', label: '2026-12-14', valor: 18 }
          ],
          porPeriodo: [
            { chave: 'MANHA', label: 'Manhã', valor: 19 },
            { chave: 'TARDE', label: 'Tarde', valor: 13 }
          ],
          porFilial: [{ chave: String(activeFilialId), label: activeFilialNome, valor: 32 }],
          porMotorista: [{ chave: '10', label: 'Carlos Silva', valor: 20 }],
          porVeiculo: [{ chave: '20', label: 'ABC-1234', valor: 32 }],
          porRegiao: [{ chave: '30', label: 'Taguatinga', valor: 22 }]
        },
        percentuais: { concluidas: 87.5, atrasadas: 6.25, integrais: 84.38, parciais: 3.12 },
        temposMedios: { vendaEntregaMin: 245, separacaoMin: 34, carregamentoMin: 18 }
      });
      return;
    }

    if (pathname === '/api/logistica/indicadores') {
      await json({
        dataInicio: '2026-11-15',
        dataFim: '2026-12-14',
        otifPercent: 91.5,
        onTimePercent: 94.0,
        inFullPercent: 96.2,
        orderFillRatePercent: 95.0,
        lineFillRatePercent: 97.4,
        unitFillRatePercent: 98.1,
        leadTimeMediaHoras: 18.4,
        leadTimeP50Horas: 14.0,
        leadTimeP90Horas: 32.5,
        tempoFilaLiberacaoMin: 25,
        tempoPickingPackingMin: 42,
        tempoDocaEsperaMin: 18,
        tempoTransitoMin: 95,
        taxaParciaisPercent: 4.5,
        taxaInsucessoPercent: 2.1,
        ocupacaoPesoMediaPercent: 78.3,
        ocupacaoVolumeMediaPercent: 71.2,
        ocupacaoEfetivaMediaPercent: 74.8,
        custoLogisticoMedioPorEntrega: 48.9,
        produtividadePorFuncionario: [
          {
            usuarioId: 12,
            nome: 'Ana Separadora',
            lotesConcluidos: 16,
            linhasSeparadas: 320,
            unidadesSeparadas: 1450,
            horasTrabalhadas: 24,
            linhasPorHora: 13.33,
            unidadesPorHora: 60.42,
            acuracidadePercent: 99.1
          }
        ],
        totalEntregasConsideradas: 120,
        totalCanceladasExcluidasDenominador: 7
      });
      return;
    }

    if (pathname === '/api/logistica/relatorios') {
      await json(REPORT_CATALOG_ITEMS);
      return;
    }

    if (pathname.startsWith('/api/logistica/relatorios/')) {
      const tipo = decodeURIComponent(pathname.replace('/api/logistica/relatorios/', ''));
      await json({
        tipo,
        titulo: 'Entregas por Período',
        descricao: 'Visão consolidada',
        dataInicio: '2026-11-15',
        dataFim: '2026-12-14',
        geradoEm: '2026-12-14T11:00:00',
        totalRegistros: 1,
        resumo: { totalOrdens: 1, pesoTotalKg: 120 },
        colunas: [
          { chave: 'numeroOrdem', titulo: 'Ordem' },
          { chave: 'clienteNome', titulo: 'Cliente' }
        ],
        linhas: [{ numeroOrdem: 'OE-000401', clienteNome: 'Construtora Alfa Ltda' }]
      });
      return;
    }

    if (pathname === '/api/logistica/transporte/evidencias/7001/conteudo') {
      await route.fulfill({
        status: 200,
        contentType: 'image/png',
        body: SAMPLE_PNG_BYTES
      });
      return;
    }

    if (pathname === '/api/logistica/ocorrencias') {
      await json(
        emptyPageResponse([
          {
            id: 501,
            ordemEntregaId: 401,
            numeroOrdem: 'OE-000401',
            cargaId: 88,
            numeroRomaneio: 'ROM-00088',
            vendaId: 90,
            tipoCodigo: 'CLIENTE_AUSENTE',
            descricao: 'Cliente ausente na entrega',
            encaminhamento: 'RETORNAR_FILIAL',
            status: 'ABERTA',
            evidenciaId: 7001,
            ocorridoEm: '2026-12-14T10:00:00',
            itens: [{ ordemEntregaItemId: 11, produtoId: 10, quantidade: 2 }],
            retornoGeradoId: 601,
            criadoEm: '2026-12-14T10:00:00'
          }
        ])
      );
      return;
    }

    if (pathname === '/api/logistica/retornos') {
      await json(emptyPageResponse([]));
      return;
    }

    if (pathname === '/api/logistica/separacoes/fila-resumo') {
      await json([
        { status: 'AGUARDANDO_SEPARACAO', total: 2, expressasRetirada: 1, entregasDomicilio: 1 }
      ]);
      return;
    }

    if (pathname === '/api/logistica/disponibilidade' || pathname === '/api/logistica/agendamentos/disponibilidade') {
      await json([
        {
          dataEntrega: '2026-12-20',
          janelaId: 3,
          janelaCodigo: 'MANHA',
          janelaNome: 'Manhã (08h-12h)',
          horaInicio: '08:00',
          horaFim: '12:00',
          modalidade: 'ENTREGA_DOMICILIO',
          regiaoId: 30,
          capacidadePedidos: 10,
          pedidosAlocados: 2,
          vagasRestantes: 8,
          capacidadePesoKg: 2000,
          pesoAlocadoKg: 300,
          capacidadeVolumeM3: 20,
          volumeAlocadoM3: 2,
          bloqueado: false
        }
      ]);
      return;
    }

    if (pathname === '/api/logistica/agendamentos/calendario') {
      await json([
        {
          data: '2026-12-14',
          bloqueado: false,
          totalAgendamentos: 1,
          agendamentos: []
        }
      ]);
      return;
    }

    if (pathname === '/api/logistica/parametros') {
      await json({
        id: 1,
        empresaId: 1,
        filialId: activeFilialId,
        politicaEstoque: 'BAIXA_CAIXA_COM_CUSTODIA',
        reservarPreCaixa: true,
        exigirConferenciaCega: true,
        bloquearSobrecargaVeiculo: true,
        toleranciaSobrecargaPct: 5,
        permitirAgendamentoParcial: true,
        prazoMinimoHorasAgendamento: 2,
        prazoValidadeRetiradaDias: 7,
        slaSeparacaoMinutos: 45,
        slaExpedicaoMinutos: 30,
        pesoLimiteRetiradaImediataKg: 50,
        volumeLimiteRetiradaImediataM3: 0.5
      });
      return;
    }

    if (pathname === '/api/logistica/classificar-modalidade') {
      await json({
        modalidadeDominante: 'ENTREGA_DOMICILIO',
        pedidoHibrido: false,
        pesoTotalKg: 50,
        volumeTotalM3: 0.08,
        itens: [
          {
            produtoId: 10,
            descricao: 'Cimento CP-II 50kg',
            quantidade: 1,
            modalidadeSugerida: 'ENTREGA_DOMICILIO',
            modalidadesPermitidas: ['RETIRADA_IMEDIATA', 'RETIRADA_EXPEDICAO', 'ENTREGA_DOMICILIO'],
            motivo: 'Peso compatível',
            pesoTotalKg: 50,
            volumeTotalM3: 0.08,
            saldoVendavel: 120,
            exigeExpedicao: false
          }
        ]
      });
      return;
    }

    if (pathname === '/api/logistica/janelas') {
      await json([
        {
          id: 3,
          codigo: 'MANHA',
          nome: 'Manhã',
          horaInicio: '08:00',
          horaFim: '12:00',
          capacidadePedidos: 10,
          capacidadePesoKg: 2000,
          capacidadeVolumeM3: 20,
          ativo: true
        }
      ]);
      return;
    }

    if (pathname === '/api/logistica/regioes') {
      await json([{ id: 30, nome: 'Taguatinga', ativo: true }]);
      return;
    }

    if (
      pathname === '/api/logistica/agendamentos' ||
      pathname === '/api/logistica/pedidos-pendentes' ||
      pathname === '/api/logistica/separacoes' ||
      pathname === '/api/logistica/conferencias' ||
      pathname === '/api/logistica/ordens-entrega' ||
      pathname === '/api/logistica/cargas' ||
      pathname === '/api/logistica/notificacoes'
    ) {
      await json(emptyPageResponse([]));
      return;
    }

    if (
      pathname === '/api/logistica/transporte/motorista/cargas' ||
      pathname === '/api/logistica/veiculos' ||
      pathname === '/api/logistica/motoristas' ||
      pathname === '/api/logistica/ajudantes' ||
      pathname === '/api/logistica/rotas' ||
      pathname === '/api/logistica/enderecos-estoque' ||
      pathname === '/api/logistica/motivos-ocorrencia' ||
      pathname === '/api/logistica/bloqueios-calendario'
    ) {
      await json([]);
      return;
    }

    await json({});
  });
}

async function loginViaForm(page: Page, username: string): Promise<void> {
  await page.goto('/login');
  const fields = page.locator('label.field input');
  await fields.nth(0).fill(username);
  await fields.nth(1).fill(TEST_PASSWORD);
  await page.locator('label.check-row input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Entrar com segurança' }).click();
  await expect(page).toHaveURL(/\/$/);
}

async function setThemeViaHeaderToggle(page: Page, target: 'dark' | 'light'): Promise<void> {
  const isCurrentlyDark = await page.evaluate(() =>
    document.documentElement.getAttribute('data-theme') === 'dark-executive'
  );
  if ((target === 'dark' && !isCurrentlyDark) || (target === 'light' && isCurrentlyDark)) {
    const label = target === 'dark' ? 'Alternar para tema escuro' : 'Alternar para tema claro';
    await page.locator('ion-header.app-header').getByRole('button', { name: label }).click();
  }
  await expect
    .poll(() => page.evaluate(() => document.documentElement.getAttribute('data-theme')))
    .toBe(target === 'dark' ? 'dark-executive' : 'premium-light');
}

async function assertWcagTokenContrast(page: Page): Promise<{ canvasRatio: number; surfaceRatio: number }> {
  return page.evaluate(() => {
    const parseColor = (raw: string): [number, number, number] => {
      const probe = document.createElement('span');
      probe.style.color = raw;
      document.body.appendChild(probe);
      const computed = getComputedStyle(probe).color;
      probe.remove();
      const match = computed.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
      if (!match) {
        throw new Error(`Cor CSS inválida: ${raw} -> ${computed}`);
      }
      return [Number(match[1]), Number(match[2]), Number(match[3])];
    };

    const relativeLuminance = ([r, g, b]: [number, number, number]): number => {
      const channel = (c: number) => {
        const s = c / 255;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
      };
      return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
    };

    const contrastRatio = (fg: [number, number, number], bg: [number, number, number]): number => {
      const l1 = relativeLuminance(fg);
      const l2 = relativeLuminance(bg);
      const lighter = Math.max(l1, l2);
      const darker = Math.min(l1, l2);
      return (lighter + 0.05) / (darker + 0.05);
    };

    const styles = getComputedStyle(document.documentElement);
    const textPrimary = parseColor(styles.getPropertyValue('--apex-text-primary').trim());
    const bgCanvas = parseColor(styles.getPropertyValue('--apex-bg-canvas').trim());
    const bgSurface = parseColor(styles.getPropertyValue('--apex-bg-surface').trim());

    return {
      canvasRatio: contrastRatio(textPrimary, bgCanvas),
      surfaceRatio: contrastRatio(textPrimary, bgSurface)
    };
  });
}

test.describe('Logística e Entregas — Fluxo Completo, PDV 3 Modalidades, RBAC e Acessibilidade', () => {
  test('navega por todas as 15 rotas do módulo Logística, valida preview de evidência, ARIA e zero erros', async ({ page }) => {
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

    await installLogisticsApiMock(page, {
      login: 'v5_gerente',
      roles: ['ROLE_GERENTE']
    });
    await loginViaForm(page, 'v5_gerente');

    for (const item of LOGISTICS_ROUTE_EXPECTATIONS) {
      await page.goto(item.path);
      await expect(page).toHaveURL(new RegExp(`${item.path.replace(/\//g, '\\/')}$`));

      const activePage = page.locator('ion-router-outlet > .ion-page:not(.ion-page-hidden)').first();
      await expect(activePage.locator('ion-content').first()).toBeVisible({ timeout: 15_000 });
      await expect(activePage.locator('main.page')).toBeVisible();
      await expect(activePage.locator('h1').first()).toContainText(item.title);

      const overflow = await page.evaluate(() => ({
        scrollWidth: document.documentElement.scrollWidth,
        innerWidth: window.innerWidth
      }));
      expect(overflow.scrollWidth, `Overflow horizontal em ${item.path}`).toBeLessThanOrEqual(overflow.innerWidth + 2);
    }

    // Dashboard: 15 contadores, gráficos SVG e botões de modo com aria-pressed
    await page.goto('/logistics/dashboard');
    await expect(page.locator('.l5-counter-card')).toHaveCount(15);
    await expect(page.locator('svg').first()).toBeVisible();
    const dailyBarBtn = page.locator('.l5-mode-switch[aria-label="Modo do gráfico diário"] button', { hasText: 'Barras' });
    await expect(dailyBarBtn).toHaveAttribute('aria-pressed', 'false');
    await dailyBarBtn.click();
    await expect(dailyBarBtn).toHaveAttribute('aria-pressed', 'true');

    // Ocorrências: preview de evidência usa .l5-evidence-card e .l5-evidence-img
    await page.goto('/logistics/occurrences');
    await page.locator('button.log-lote-row', { hasText: '#501' }).first().click();
    await page.getByRole('button', { name: 'Ver Evidência' }).first().click();
    const evidenceCard = page.locator('.l5-evidence-card');
    const evidenceImg = page.locator('.l5-evidence-img');
    await expect(evidenceCard).toBeVisible();
    await expect(evidenceImg).toBeVisible();
    const evidenceStyles = await evidenceImg.evaluate((el) => {
      const cs = getComputedStyle(el);
      return { maxHeight: cs.maxHeight, objectFit: cs.objectFit };
    });
    expect(evidenceStyles.maxHeight).toBe('220px');
    expect(evidenceStyles.objectFit).toBe('contain');
    await page.getByRole('button', { name: 'Fechar Imagem' }).click();
    await expect(evidenceCard).toHaveCount(0);

    // Relatórios: catálogo com 20 rádios acessíveis (role="radio" + aria-checked)
    await page.goto('/logistics/reports');
    await page.getByRole('tab', { name: /20 Relatórios Logísticos/ }).click();
    const radios = page.locator('.l5-catalog-grid [role="radio"]');
    await expect(radios).toHaveCount(20);
    await expect(radios.first()).toHaveAttribute('aria-checked', 'true');
    await radios.nth(4).click();
    await expect(radios.nth(4)).toHaveAttribute('aria-checked', 'true');
    await expect(radios.first()).toHaveAttribute('aria-checked', 'false');

    expect(pageErrors).toEqual([]);
    expect(consoleErrors).toEqual([]);
    expect(serverErrors).toEqual([]);
  });

  test('executa fluxo das 3 modalidades no PDV (No Ato, Retira Expedição e Entrega em Domicílio)', async ({ page }) => {
    const capturedVendas: Array<Record<string, unknown>> = [];

    await installLogisticsApiMock(page, {
      login: 'v5_vendedor',
      roles: ['ROLE_VENDEDOR'],
      onVendaPost: (payload) => capturedVendas.push(payload)
    });
    await loginViaForm(page, 'v5_vendedor');

    await page.goto('/pos');
    await expect(page.locator('h1:visible')).toContainText('Frente de Loja · Pré-venda');

    const addItemToCart = async () => {
      const row = page.locator('.product-row', { hasText: 'Cimento CP-II 50kg' }).first();
      await expect(row).toBeVisible();
      await row.getByRole('button', { name: 'Adicionar', exact: true }).click();
      await expect(page.locator('.cart-item-card')).toHaveCount(1);
    };

    // 1. Modalidade No Ato (RETIRADA_IMEDIATA)
    await addItemToCart();
    await page.getByRole('button', { name: 'Tudo no Ato' }).click();
    await expect(page.locator('#pdv-end-entrega')).toHaveCount(0);
    await page.getByRole('button', { name: /Enviar para o Caixa/ }).click();
    await expect(page.locator('.pdv-page')).toContainText('enviada para pagamento no Caixa');

    // 2. Modalidade Retira Expedição (RETIRADA_EXPEDICAO)
    await addItemToCart();
    await page.getByRole('button', { name: 'Tudo Expedição' }).click();
    await expect(page.locator('#pdv-end-entrega')).toHaveCount(0);
    await page.getByRole('button', { name: /Enviar para o Caixa/ }).click();
    await expect(page.locator('.pdv-page')).toContainText('enviada para pagamento no Caixa');

    // 3. Modalidade Entrega em Domicílio (ENTREGA_DOMICILIO) com data e janela disponível
    await addItemToCart();
    await page.getByRole('button', { name: 'Tudo Entrega' }).click();
    await expect(page.locator('#pdv-end-entrega')).toBeVisible();
    await expect(page.locator('#pdv-data-entrega')).toBeVisible();
    await expect(page.locator('#pdv-janela-entrega')).toBeVisible();
    await page.locator('#pdv-data-entrega').fill('2026-12-20');
    await page.locator('#pdv-janela-entrega').selectOption({ index: 1 });
    await page.getByRole('button', { name: /Enviar para o Caixa/ }).click();
    await expect(page.locator('.pdv-page')).toContainText('enviada para pagamento no Caixa');

    expect(capturedVendas).toHaveLength(3);
    expect(capturedVendas[0]['tipoEntrega']).toBeUndefined();
    expect((capturedVendas[0]['itens'] as Array<Record<string, unknown>>)[0]['modalidadeEntrega']).toBe('RETIRADA_IMEDIATA');

    expect(capturedVendas[1]['tipoEntrega']).toBe('RETIRADA_EXPEDICAO');
    expect((capturedVendas[1]['itens'] as Array<Record<string, unknown>>)[0]['modalidadeEntrega']).toBe('RETIRADA_EXPEDICAO');

    expect(capturedVendas[2]['tipoEntrega']).toBe('ENTREGA_DOMICILIO');
    expect(capturedVendas[2]['dataEntregaPrevista']).toBe('2026-12-20');
    expect(capturedVendas[2]['janelaEntregaId']).toBe(3);
    expect((capturedVendas[2]['itens'] as Array<Record<string, unknown>>)[0]['modalidadeEntrega']).toBe('ENTREGA_DOMICILIO');
  });

  test('garante isolamento RBAC, featureGuard e isolamento multi-filial com rotação de token por filial', async ({ page }) => {
    // 1. ROLE_ADMIN_MASTER não pode acessar rotas operacionais de logística
    await installLogisticsApiMock(page, {
      login: 'v5_admin_master',
      roles: ['ROLE_ADMIN_MASTER']
    });
    await loginViaForm(page, 'v5_admin_master');
    await expect(page.locator('ion-menu ion-item[href^="/logistics"]')).toHaveCount(0);

    await page.goto('/logistics/dashboard');
    await expect(page).toHaveURL(/\/login\?redirect=%2Flogistics%2Fdashboard&reason=forbidden/);
    await expect(page.getByText('Acesso negado para este perfil.')).toBeVisible();

    await page.goto('/logistics/driver');
    await expect(page).toHaveURL(/\/login\?redirect=%2Flogistics%2Fdriver&reason=forbidden/);

    // 2. ROLE_MOTORISTA acessa /logistics/driver e /logistics/occurrences, mas é bloqueado em /logistics/settings e /logistics/reports
    await page.unrouteAll();
    await installLogisticsApiMock(page, {
      login: 'v5_motorista',
      roles: ['ROLE_MOTORISTA']
    });
    await loginViaForm(page, 'v5_motorista');

    await page.goto('/logistics/driver');
    await expect(page.locator('h1:visible')).toContainText('Painel do Motorista');

    await page.goto('/logistics/settings');
    await expect(page).toHaveURL(/\/login\?redirect=%2Flogistics%2Fsettings&reason=forbidden/);

    await page.goto('/logistics/reports');
    await expect(page).toHaveURL(/\/login\?redirect=%2Flogistics%2Freports&reason=forbidden/);

    // 3. Feature guard bloqueia tenant sem LOGISTICS_DELIVERY
    await page.unrouteAll();
    await installLogisticsApiMock(page, {
      login: 'v5_gerente',
      roles: ['ROLE_GERENTE'],
      features: ['BASIC_PRICING', 'FINANCIAL_CORE']
    });
    await loginViaForm(page, 'v5_gerente');
    await page.goto('/logistics/dashboard');
    await expect(page).toHaveURL(/\/login\?redirect=%2Flogistics%2Fdashboard&reason=feature-not-licensed/);

    // 4. Multi-filial: troca de filial atualiza contexto ativo, envia JWT da nova filial e bloqueia filial não autorizada (403)
    await page.unrouteAll();
    const observedDashboardAuthHeaders: string[] = [];
    await installLogisticsApiMock(page, {
      login: 'v5_gerente',
      roles: ['ROLE_GERENTE'],
      filialId: 1,
      onLogisticsRequest: (pathname, headers) => {
        if (pathname === '/api/logistica/dashboard' && headers['authorization']) {
          observedDashboardAuthHeaders.push(headers['authorization']);
        }
      }
    });
    await loginViaForm(page, 'v5_gerente');

    const branchSelect = page.locator('ion-header.app-header .branch-switcher select');
    await expect(branchSelect).toBeVisible();
    await branchSelect.selectOption('2');
    await expect
      .poll(() => page.evaluate(() => localStorage.getItem('apex.activeFilialId')))
      .toBe('2');

    await page.goto('/logistics/dashboard');
    await expect(page.locator('h1:visible')).toContainText('Dashboard Operacional de Entregas');
    await expect(page.locator('.apex-pill--info').first()).toContainText('Filial 2 - Norte');
    expect(observedDashboardAuthHeaders).toContain('Bearer mock-jwt-filial-2');

    const forbiddenSwitchStatus = await page.evaluate(async () => {
      const token = sessionStorage.getItem('apex.accessToken') || '';
      const res = await fetch('/api/auth/trocar-filial', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${token}`,
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ filialId: 999999 })
      });
      return res.status;
    });
    expect(forbiddenSwitchStatus).toBe(403);
  });

  test('alterna Dark Executive <-> Premium Light sem contraste quebrado e valida landmarks/ARIA/teclado', async ({ page }) => {
    await installLogisticsApiMock(page, {
      login: 'v5_gerente',
      roles: ['ROLE_GERENTE']
    });
    await loginViaForm(page, 'v5_gerente');

    await page.goto('/logistics/dashboard');
    await expect(page.locator('h1:visible')).toContainText('Dashboard Operacional de Entregas');

    // Landmarks e navegação por teclado
    await expect(page.locator('nav[aria-label="Menu principal"]')).toBeVisible();
    await expect(page.locator('main.page')).toBeVisible();

    let focusedTag = 'BODY';
    for (let i = 0; i < 6; i++) {
      await page.keyboard.press('Tab');
      focusedTag = await page.evaluate(() => document.activeElement?.tagName || 'BODY');
      if (focusedTag !== 'BODY') break;
    }
    expect(focusedTag).not.toBe('BODY');

    for (const theme of ['light', 'dark'] as const) {
      await setThemeViaHeaderToggle(page, theme);

      await page.goto('/logistics/dashboard');
      const dashContrast = await assertWcagTokenContrast(page);
      expect(dashContrast.canvasRatio, `Contraste canvas em dashboard (${theme})`).toBeGreaterThanOrEqual(4.5);
      expect(dashContrast.surfaceRatio, `Contraste surface em dashboard (${theme})`).toBeGreaterThanOrEqual(4.5);

      await page.goto('/logistics/occurrences');
      await expect(page.locator('main.page [role="tablist"] [role="tab"][aria-selected="true"]')).toHaveCount(1);
      await page.locator('button.log-lote-row', { hasText: '#501' }).first().click();
      await page.getByRole('button', { name: 'Ver Evidência' }).first().click();
      await expect(page.locator('.l5-evidence-card')).toBeVisible();
      const occContrast = await assertWcagTokenContrast(page);
      expect(occContrast.surfaceRatio, `Contraste surface em occurrences (${theme})`).toBeGreaterThanOrEqual(4.5);

      await page.goto('/logistics/reports');
      await expect(page.locator('main.page [role="tablist"] [role="tab"][aria-selected="true"]')).toHaveCount(1);
      await page.getByRole('tab', { name: /20 Relatórios Logísticos/ }).click();
      await expect(page.locator('[role="radiogroup"] [role="radio"][aria-checked="true"]')).toHaveCount(1);
    }
  });
});
