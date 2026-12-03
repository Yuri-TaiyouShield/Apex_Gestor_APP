import { TestBed } from '@angular/core/testing';
import { addIcons } from 'ionicons';
import { businessOutline, checkmarkCircleOutline, syncOutline, warningOutline } from 'ionicons/icons';
import { of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { NfeXmlPreview, Produto } from '../core/models';
import { SessionService } from '../core/session.service';
import { ToastService } from '../core/ui/toast.service';
import { InvoiceEntryPage } from './invoice-entry.page';

describe('InvoiceEntryPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;

  const samplePreview: NfeXmlPreview = {
    chaveAcesso: '35261133445566000100550010000001011000001018',
    xmlHashSha256: 'abc',
    numero: '101',
    serie: '1',
    cnpjDestinatario: '11222333000181',
    filialAtivaCnpj: '11222333000181',
    destinatarioCompativel: true,
    notaDuplicada: false,
    sefazVerificada: false,
    avisoSefaz: 'Sem consulta SEFAZ',
    avisos: [],
    impedimentos: [],
    fornecedor: {
      existente: false,
      cnpj: '33445566000100',
      razaoSocial: 'Distribuidora XML Ltda'
    },
    valorProdutos: 120,
    valorFrete: 10,
    valorSeguro: 0,
    valorDesconto: 0,
    outrasDespesas: 0,
    valorIpi: 0,
    valorIcmsSt: 0,
    valorTotal: 130,
    totalItens: 1,
    itensDePara: 0,
    itensEan: 0,
    itensNovos: 1,
    itensRevisao: 1,
    itens: [
      {
        numeroItem: 1,
        codigoFornecedor: 'CX-01',
        descricaoXml: 'Caixa 12un',
        eanValido: false,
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
        custoAquisicaoTotal: 130,
        nivelReconhecimento: 'NOVO_PRODUTO',
        statusConferencia: 'REVISAO_OBRIGATORIA',
        fatorConversaoSugerido: 1,
        quantidadeEstoqueCalculada: 2,
        custoUnitarioEfetivoCalculado: 65,
        precoVendaSugerido: 90
      }
    ],
    duplicatas: [{ numero: '001', vencimento: '2027-02-10', valor: 130 }],
    xmlOriginal: '<nfeProc/>'
  };

  beforeEach(() => {
    addIcons({
      'business-outline': businessOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'list',
      'listarNfsEntrada',
      'preAnalisarNfeXmlTexto',
      'efetivarNfeXml'
    ]);
    apiSpy.list.and.returnValue(of([] as Produto[]) as never);
    apiSpy.listarNfsEntrada.and.returnValue(of([]));
    apiSpy.preAnalisarNfeXmlTexto.and.returnValue(of(samplePreview));
    apiSpy.efetivarNfeXml.and.returnValue(of({
      idNfEntrada: 50,
      numero: '101',
      serie: '1',
      valorTotal: 130,
      empresaId: 1,
      filialId: 1,
      sefazVerificada: false,
      itens: []
    }));

    TestBed.configureTestingModule({
      imports: [InvoiceEntryPage],
      providers: [
        { provide: ApexApiService, useValue: apiSpy },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
  });

  it('exibe aviso manual sem SEFAZ, recalcula conversao e efetiva entrada XML', () => {
    const fixture = TestBed.createComponent(InvoiceEntryPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('sefazVerificada = false');

    cmp.rawXmlInput = '<nfeProc/>';
    cmp.preAnalyzeRawXml();
    expect(cmp.itemDrafts.length).toBe(1);
    expect(cmp.itemDrafts[0].confirmarAtualizacaoDePara).toBeFalse();
    expect(cmp.filteredItemDrafts().length).toBe(1);
    cmp.activeFilter = 'REVISAO';
    expect(cmp.filteredItemDrafts().length).toBe(1);
    cmp.activeFilter = 'ALL';

    cmp.criarFornecedorAutomatico = false;
    expect(cmp.canCommit()).toBeFalse();
    cmp.criarFornecedorAutomatico = true;
    expect(cmp.canCommit()).toBeTrue();

    cmp.itemDrafts[0].fatorConversao = 12;
    expect(cmp.computedStockQty(cmp.itemDrafts[0])).toBe(24);
    expect(cmp.computedUnitCost(cmp.itemDrafts[0])).toBeCloseTo(130 / 24, 4);

    cmp.efetivarEntrada();
    expect(apiSpy.efetivarNfeXml).toHaveBeenCalledTimes(1);
    const req = apiSpy.efetivarNfeXml.calls.mostRecent().args[0];
    expect(req.fornecedorNovo?.cnpj).toBe('33445566000100');
    expect(req.itens[0].fatorConversao).toBe(12);
    expect(req.itens[0].confirmarAtualizacaoDePara).toBeFalse();
    expect(req.gerarContasPagar).toBeTrue();
  });
});
