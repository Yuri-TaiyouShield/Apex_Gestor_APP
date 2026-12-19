import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { AuthService } from '../auth.service';
import {
  ConfiguracaoFiscalRequest,
  EmitirNotaFiscalRequest
} from '../models/fiscal.models';
import { FiscalApiService } from './fiscal-api.service';

describe('FiscalApiService (contract parity with FiscalController)', () => {
  let service: FiscalApiService;
  let httpMock: HttpTestingController;
  const baseUrl = 'http://127.0.0.1:8080';

  beforeEach(() => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        FiscalApiService,
        { provide: ApiConfigService, useValue: { apiUrl: (path: string) => `${baseUrl}${path}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(undefined) } },
        { provide: AuthService, useValue: { user: () => ({ login: 'v5_gerente', roles: ['ROLE_GERENTE'] }) } }
      ]
    });
    service = TestBed.inject(FiscalApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('obtem e atualiza configuracao fiscal em /api/v1/fiscal/configuracao com campos reais do FiscalDtos', async () => {
    const getPromise = firstValueFrom(service.obterConfiguracaoFiscal());
    const getReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/configuracao`);
    expect(getReq.request.method).toBe('GET');
    getReq.flush({
      idConfigFiscal: 1,
      empresaId: 1,
      filialId: 1,
      crt: 1,
      ambienteFiscal: 'HOMOLOGACAO',
      serieNfe: 1,
      proximoNumeroNfe: 10,
      serieNfce: 1,
      proximoNumeroNfce: 25,
      cscTokenConfigurado: true,
      provedorFiscal: 'HOMOLOGACAO_SIMULADA',
      provedorTokenConfigurado: false,
      contingenciaAtiva: false,
      habilitarReformaTributaria: true
    });
    const config = await getPromise;
    expect(config.ambienteFiscal).toBe('HOMOLOGACAO');
    expect(config.crt).toBe(1);
    expect(config.serieNfce).toBe(1);

    const payload: ConfiguracaoFiscalRequest = {
      crt: 1,
      ambienteFiscal: 'HOMOLOGACAO',
      serieNfe: 1,
      serieNfce: 2,
      cscId: '000001'
    };
    const putPromise = firstValueFrom(service.salvarConfiguracaoFiscal(payload));
    const putReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/configuracao`);
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body).toEqual(payload);
    putReq.flush({ ...config, serieNfce: 2 });
    const updated = await putPromise;
    expect(updated.serieNfce).toBe(2);
  });

  it('emite, lista, detalha, consulta, cancela, corrige e inutiliza notas em /api/v1/fiscal/notas', async () => {
    const emitPayload: EmitirNotaFiscalRequest = {
      vendaId: 42,
      modelo: '65',
      destinatario: { cpfCnpj: '12345678909', nomeRazao: 'Consumidor Teste' },
      itens: [
        {
          produtoId: 10,
          descricao: 'Cafe 500g',
          ncm: '09012100',
          unidade: 'UN',
          quantidade: 1,
          valorUnitario: 25.5
        }
      ],
      pagamentos: [{ meioPagamentoSefaz: '17', valorPago: 25.5 }]
    };

    const emitPromise = firstValueFrom(service.emitirNotaFiscal(emitPayload, 'idem-fiscal-1'));
    const emitReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/emitir`);
    expect(emitReq.request.method).toBe('POST');
    expect(emitReq.request.headers.get('Idempotency-Key')).toBe('idem-fiscal-1');
    expect(emitReq.request.body).toEqual(emitPayload);
    emitReq.flush({ idNfSaida: 99, modelo: '65', serie: 1, numero: 12, statusSefaz: 'AUTORIZADA', valorTotal: 25.5, itens: [] });
    const emitted = await emitPromise;
    expect(emitted.idNfSaida).toBe(99);
    expect(emitted.statusSefaz).toBe('AUTORIZADA');

    const listPromise = firstValueFrom(service.listarNotasFiscais(true));
    const listReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas`);
    expect(listReq.request.method).toBe('GET');
    listReq.flush([emitted]);
    expect((await listPromise).length).toBe(1);

    const detailPromise = firstValueFrom(service.buscarNotaFiscal(99));
    const detailReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99`);
    expect(detailReq.request.method).toBe('GET');
    detailReq.flush(emitted);
    expect((await detailPromise).idNfSaida).toBe(99);

    const cancelPromise = firstValueFrom(service.cancelarNotaFiscal(99, { justificativa: 'Cancelamento por erro de digitacao.' }));
    const cancelReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99/cancelar`);
    expect(cancelReq.request.method).toBe('POST');
    expect(cancelReq.request.body).toEqual({ justificativa: 'Cancelamento por erro de digitacao.' });
    cancelReq.flush({ idEventoNf: 1, tipoEvento: 'CANCELAMENTO', sequenciaEvento: 1 });
    expect((await cancelPromise).tipoEvento).toBe('CANCELAMENTO');

    const ccePromise = firstValueFrom(service.enviarCartaCorrecao(99, { correcao: 'Correcao de endereco de entrega.' }));
    const cceReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99/carta-correcao`);
    expect(cceReq.request.method).toBe('POST');
    expect(cceReq.request.body).toEqual({ correcao: 'Correcao de endereco de entrega.' });
    cceReq.flush({ idEventoNf: 2, tipoEvento: 'CARTA_CORRECAO', sequenciaEvento: 1 });
    expect((await ccePromise).tipoEvento).toBe('CARTA_CORRECAO');

    const inutPromise = firstValueFrom(service.inutilizarNumeracaoFiscal({
      modelo: '65',
      serie: 1,
      numeroInicial: 20,
      numeroFinal: 25,
      justificativa: 'Salto de numeracao por falha local.'
    }));
    const inutReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/inutilizar`);
    expect(inutReq.request.method).toBe('POST');
    inutReq.flush({ idInutilizacao: 5, modelo: '65', serie: 1, numeroInicial: 20, numeroFinal: 25 });
    expect((await inutPromise).idInutilizacao).toBe(5);
  });

  it('baixa XML, DANFE PDF e ESC/POS nas rotas exatas de FiscalController', async () => {
    const xmlPromise = firstValueFrom(service.downloadXml(99));
    const xmlReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99/xml`);
    expect(xmlReq.request.method).toBe('GET');
    expect(xmlReq.request.responseType).toBe('text');
    xmlReq.flush('<nfeProc />');
    expect(await xmlPromise).toBe('<nfeProc />');

    const danfePromise = firstValueFrom(service.downloadDanfePdf(99, 80));
    const danfeReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99/danfe?larguraMm=80`);
    expect(danfeReq.request.method).toBe('GET');
    expect(danfeReq.request.responseType).toBe('blob');
    danfeReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
    expect((await danfePromise).size).toBeGreaterThan(0);

    const escposPromise = firstValueFrom(service.downloadDanfeEscPos(99));
    const escposReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/notas/99/escpos`);
    expect(escposReq.request.method).toBe('GET');
    expect(escposReq.request.responseType).toBe('blob');
    escposReq.flush(new Blob([new Uint8Array([0x1b, 0x40])], { type: 'application/octet-stream' }));
    expect((await escposPromise).size).toBe(2);
  });

  it('gerencia certificados, contingencia outbox, status SEFAZ e pacote do Portal do Contador', async () => {
    const certsPromise = firstValueFrom(service.listarCertificados());
    const certsReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/certificados`);
    expect(certsReq.request.method).toBe('GET');
    certsReq.flush([]);
    expect(await certsPromise).toEqual([]);

    const outboxPromise = firstValueFrom(service.listarOutboxContingencia(true));
    const outboxReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/contingencia/outbox`);
    expect(outboxReq.request.method).toBe('GET');
    outboxReq.flush([]);
    expect(await outboxPromise).toEqual([]);

    const sefazPromise = firstValueFrom(service.consultarStatusSefaz('65'));
    const sefazReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/sefaz/status?modelo=65`);
    expect(sefazReq.request.method).toBe('GET');
    sefazReq.flush({ disponivel: true, codigoStatusSefaz: '107', motivoSefaz: 'Servico em Operacao', requerCertificadoA1Real: false });
    expect((await sefazPromise).disponivel).toBeTrue();

    const pacotePromise = firstValueFrom(service.exportarPacoteContador('2026-11'));
    const pacoteReq = httpMock.expectOne(`${baseUrl}/api/v1/fiscal/portal-contador/pacote?competencia=2026-11`);
    expect(pacoteReq.request.method).toBe('GET');
    expect(pacoteReq.request.responseType).toBe('blob');
    pacoteReq.flush(new Blob(['PK'], { type: 'application/zip' }));
    expect((await pacotePromise).size).toBe(2);
  });
});
